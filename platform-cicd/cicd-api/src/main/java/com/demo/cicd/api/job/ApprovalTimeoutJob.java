package com.demo.cicd.api.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.Decision;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.PipelineApproval;
import com.demo.cicd.dao.mapper.PipelineApprovalMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审批超时扫描（expire_time 过期仍未处理则告警/忽略，保留扩展点）。
 */
@Component
public class ApprovalTimeoutJob {

    private final PipelineApprovalMapper approvalMapper;

    public ApprovalTimeoutJob(PipelineApprovalMapper approvalMapper) {
        this.approvalMapper = approvalMapper;
    }

    @Scheduled(fixedDelay = 60_000)
    public void scan() {
        List<PipelineApproval> expired = approvalMapper.selectList(
                Wrappers.<PipelineApproval>lambdaQuery()
                        .eq(PipelineApproval::getDecision, Decision.PENDING.name())
                        .isNotNull(PipelineApproval::getExpireTime)
                        .lt(PipelineApproval::getExpireTime, LocalDateTime.now())
                        .last("LIMIT 100"));
        // 超时策略留待扩展：可告警或自动驳回。
        expired.forEach(a -> {
            // no-op baseline
        });
    }
}
