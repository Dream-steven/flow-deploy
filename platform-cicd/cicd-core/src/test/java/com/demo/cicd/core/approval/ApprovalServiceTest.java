package com.demo.cicd.core.approval;

import com.demo.cicd.common.constant.Decision;
import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.PipelineApproval;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineApprovalMapper;
import com.demo.cicd.dao.mapper.PipelineEnvMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批服务验收：直接复现「管理员自己发版后无法审批」的缺陷并锁定修复。
 */
@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock
    PipelineApprovalMapper approvalMapper;
    @Mock
    PipelineExecutionMapper executionMapper;
    @Mock
    PipelineEnvMapper envMapper;
    @Mock
    ExecutionStateService stateService;
    @Mock
    ConfigService configService;
    @Mock
    MessagePublisher messagePublisher;

    ApprovalService service;

    @BeforeEach
    void setUp() {
        service = new ApprovalService(approvalMapper, executionMapper, envMapper, stateService,
                new ApproverPolicy(), configService, messagePublisher);
        when(configService.getBool("approval.enforceDifferentApprover", true)).thenReturn(true);
    }

    @Test
    void adminApprovesOwnApplication() {
        givenPendingApproval(1L);

        PipelineApproval result = service.approve(10L, 1L, "ADMIN", "同意上线");

        assertThat(result.getDecision()).isEqualTo(Decision.APPROVED.name());
        verify(stateService).transition(100L, ExecStatus.WAITING_APPROVAL, ExecStatus.QUEUED);
        verify(messagePublisher).publishResume(any());
    }

    @Test
    void approverCannotApproveOwnApplication() {
        givenPendingApproval(1L);

        assertThatThrownBy(() -> service.approve(10L, 1L, "APPROVER", "同意上线"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.APPR_5002);
        verify(stateService, never()).transition(anyLong(), any(), any());
    }

    private void givenPendingApproval(Long applicantId) {
        PipelineApproval approval = new PipelineApproval();
        approval.setId(10L);
        approval.setExecutionId(100L);
        approval.setApplicantId(applicantId);
        approval.setDecision(Decision.PENDING.name());
        when(approvalMapper.selectById(10L)).thenReturn(approval);

        PipelineExecution exe = new PipelineExecution();
        exe.setId(100L);
        exe.setStatus(ExecStatus.WAITING_APPROVAL.name());
        when(executionMapper.selectById(100L)).thenReturn(exe);
    }
}
