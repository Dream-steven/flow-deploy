package com.demo.cicd.core.approval;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 审批人策略验收：系统管理员是最高审批人，可审批包括自己发起的发版。
 */
class ApproverPolicyTest {

    private final ApproverPolicy policy = new ApproverPolicy();

    @Test
    void adminCanApproveOwnApplication() {
        assertThatCode(() -> policy.assertNotApplicant(1L, 1L, "ADMIN", true))
                .doesNotThrowAnyException();
    }

    @Test
    void adminRoleIsCaseInsensitive() {
        assertThatCode(() -> policy.assertNotApplicant(1L, 1L, "admin", true))
                .doesNotThrowAnyException();
    }

    @Test
    void approverCannotApproveOwnApplicationWhenEnforced() {
        assertThatThrownBy(() -> policy.assertNotApplicant(1L, 1L, "APPROVER", true))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.APPR_5002);
    }

    @Test
    void approverCanApproveOthers() {
        assertThatCode(() -> policy.assertNotApplicant(1L, 2L, "APPROVER", true))
                .doesNotThrowAnyException();
    }

    @Test
    void sameApproverAllowedWhenNotEnforced() {
        assertThatCode(() -> policy.assertNotApplicant(1L, 1L, "APPROVER", false))
                .doesNotThrowAnyException();
    }

    @Test
    void nullApplicantNeverBlocks() {
        assertThatCode(() -> policy.assertNotApplicant(null, 1L, "APPROVER", true))
                .doesNotThrowAnyException();
    }
}
