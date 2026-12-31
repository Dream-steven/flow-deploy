package com.demo.cicd.core.approval;

import com.demo.cicd.common.constant.RoleCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * 审批人策略：enforceDifferentApprover 与角色校验。
 */
@Component
public class ApproverPolicy {

    public void assertNotApplicant(Long applicantId, Long approverId, String roleCode, boolean enforceDifferent) {
        // 系统管理员是最高审批人，可审批包括自己发起的发版，否则管理员将无法发版
        if (RoleCode.ADMIN.name().equalsIgnoreCase(roleCode)) {
            return;
        }
        if (enforceDifferent && applicantId != null && applicantId.equals(approverId)) {
            throw new BizException(ErrorCode.APPR_5002);
        }
    }
}
