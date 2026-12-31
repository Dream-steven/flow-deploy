package com.demo.cicd.core.approval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.constant.Decision;
import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ResumeMessage;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.PipelineApproval;
import com.demo.cicd.dao.entity.PipelineEnv;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineApprovalMapper;
import com.demo.cicd.dao.mapper.PipelineEnvMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 审批：建单、通过、驳回、resume 投递。
 */
@Service
public class ApprovalService {

    private final PipelineApprovalMapper approvalMapper;
    private final PipelineExecutionMapper executionMapper;
    private final PipelineEnvMapper envMapper;
    private final ExecutionStateService stateService;
    private final ApproverPolicy approverPolicy;
    private final ConfigService configService;
    private final MessagePublisher messagePublisher;

    public ApprovalService(PipelineApprovalMapper approvalMapper,
                           PipelineExecutionMapper executionMapper,
                           PipelineEnvMapper envMapper,
                           ExecutionStateService stateService,
                           ApproverPolicy approverPolicy,
                           ConfigService configService,
                           MessagePublisher messagePublisher) {
        this.approvalMapper = approvalMapper;
        this.executionMapper = executionMapper;
        this.envMapper = envMapper;
        this.stateService = stateService;
        this.approverPolicy = approverPolicy;
        this.configService = configService;
        this.messagePublisher = messagePublisher;
    }

    @Transactional
    public PipelineApproval create(Long executionId, Long applicantId) {
        PipelineExecution exe = executionMapper.selectById(executionId);
        if (exe == null) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        PipelineEnv env = envMapper.selectOne(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(PipelineEnv::getEnvCode, exe.getEnvCode()));
        if (env == null || env.getIsProduction() != 1) {
            throw new BizException(ErrorCode.APPR_5008);
        }
        PipelineApproval approval = new PipelineApproval();
        approval.setExecutionId(executionId);
        approval.setStageCode("DEPLOY");
        approval.setRound(1);
        approval.setApplicantId(applicantId);
        approval.setApproverId(null);
        approval.setDecision(Decision.PENDING.name());
        approval.setApplyTime(TimeUtils.now());
        approvalMapper.insert(approval);
        stateService.transition(executionId, ExecStatus.RUNNING, ExecStatus.WAITING_APPROVAL);
        return approval;
    }

    @Transactional
    public PipelineApproval approve(Long id, Long approverId, String roleCode, String comment) {
        PipelineApproval approval = requirePending(id);
        PipelineExecution exe = requireWaiting(approval.getExecutionId());
        approverPolicy.assertNotApplicant(approval.getApplicantId(), approverId, roleCode,
                configService.getBool("approval.enforceDifferentApprover", true));

        approval.setApproverId(approverId);
        approval.setDecision(Decision.APPROVED.name());
        approval.setComment(comment);
        approval.setDecideTime(TimeUtils.now());
        approvalMapper.updateById(approval);

        stateService.transition(exe.getId(), ExecStatus.WAITING_APPROVAL, ExecStatus.QUEUED);
        try {
            messagePublisher.publishResume(new ResumeMessage(ResumeMessage.SCHEMA_VERSION, exe.getId(), id));
        } catch (Exception e) {
            throw new BizException(ErrorCode.APPR_5009);
        }
        return approval;
    }

    @Transactional
    public PipelineApproval reject(Long id, Long approverId, String roleCode, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new BizException(ErrorCode.APPR_5005);
        }
        if (comment.length() > 512) {
            throw new BizException(ErrorCode.APPR_5007);
        }
        PipelineApproval approval = requirePending(id);
        PipelineExecution exe = requireWaiting(approval.getExecutionId());
        approverPolicy.assertNotApplicant(approval.getApplicantId(), approverId, roleCode,
                configService.getBool("approval.enforceDifferentApprover", true));

        approval.setApproverId(approverId);
        approval.setDecision(Decision.REJECTED.name());
        approval.setComment(comment);
        approval.setDecideTime(TimeUtils.now());
        approvalMapper.updateById(approval);

        stateService.transition(exe.getId(), ExecStatus.WAITING_APPROVAL, ExecStatus.FAILED, target -> {
            target.setErrorCode("APPR_REJECTED");
            target.setErrorMsg("审批驳回");
            target.setEndTime(TimeUtils.now());
        });
        return approval;
    }

    public PageResult<PipelineApproval> list(PageQuery q, String decision, String scope,
                                             Long pipelineId, String from, String to,
                                             String roleCode, Long currentUserId) {
        var wrapper = Wrappers.<PipelineApproval>lambdaQuery()
                .eq(decision != null && !decision.isBlank(), PipelineApproval::getDecision, decision)
                .ge(from != null && !from.isBlank(), PipelineApproval::getApplyTime, from + " 00:00:00")
                .le(to != null && !to.isBlank(), PipelineApproval::getApplyTime, to + " 23:59:59");
        if ("MINE".equals(scope)) {
            wrapper.and(w -> w.eq(PipelineApproval::getApproverId, currentUserId)
                    .or(n -> n.eq(PipelineApproval::getDecision, Decision.PENDING.name())
                            .isNull(PipelineApproval::getApproverId)));
        }
        Page<PipelineApproval> page = approvalMapper.selectPage(
                new Page<>(q.getPage(), q.getSize()), wrapper.orderByDesc(PipelineApproval::getApplyTime));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    public PipelineApproval detail(Long id) {
        PipelineApproval approval = approvalMapper.selectById(id);
        if (approval == null) {
            throw new BizException(ErrorCode.APPR_5001);
        }
        return approval;
    }

    private PipelineApproval requirePending(Long id) {
        PipelineApproval approval = detail(id);
        if (!Decision.PENDING.name().equals(approval.getDecision())) {
            throw new BizException(ErrorCode.APPR_5004);
        }
        return approval;
    }

    private PipelineExecution requireWaiting(Long executionId) {
        PipelineExecution exe = executionMapper.selectById(executionId);
        if (exe == null) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        if (!ExecStatus.WAITING_APPROVAL.name().equals(exe.getStatus())) {
            throw new BizException(ErrorCode.APPR_5006);
        }
        return exe;
    }
}
