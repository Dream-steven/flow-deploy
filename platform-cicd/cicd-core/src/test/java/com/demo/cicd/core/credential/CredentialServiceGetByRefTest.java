package com.demo.cicd.core.credential;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.dao.entity.PipelineCredential;
import com.demo.cicd.dao.mapper.PipelineCredentialMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 凭证按引用解析验收：算子经 getByRef 拿解密 secret；不存在/停用统一 EXEC_3005。
 */
@ExtendWith(MockitoExtension.class)
class CredentialServiceGetByRefTest {

    @Mock
    PipelineCredentialMapper credentialMapper;
    @Mock
    CredentialCipher cipher;

    CredentialService service;

    @BeforeEach
    void setUp() {
        service = new CredentialService(credentialMapper, cipher);
    }

    @Test
    void resolvesEnabledCredential() {
        PipelineCredential cred = credential("git:repo", "GIT_HTTPS", "alice", true);
        when(credentialMapper.selectOne(any())).thenReturn(cred);
        when(cipher.decrypt(any(byte[].class), any(byte[].class))).thenReturn("p@ssw0rd");

        CredentialSecret secret = service.getByRef("git:repo");

        assertThat(secret.username()).isEqualTo("alice");
        assertThat(secret.secret()).isEqualTo("p@ssw0rd");
        assertThat(secret.credType()).isEqualTo("GIT_HTTPS");
    }

    @Test
    void missingCredentialThrowsExec3005() {
        when(credentialMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.getByRef("git:nope"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.EXEC_3005);
    }

    @Test
    void disabledCredentialThrowsExec3005() {
        when(credentialMapper.selectOne(any())).thenReturn(credential("git:repo", "GIT_HTTPS", "alice", false));

        assertThatThrownBy(() -> service.getByRef("git:repo"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.EXEC_3005);
    }

    private PipelineCredential credential(String ref, String type, String user, boolean enabled) {
        PipelineCredential c = new PipelineCredential();
        c.setCredentialRef(ref);
        c.setCredType(type);
        c.setUsername(user);
        c.setEnabled(enabled ? 1 : 0);
        c.setSecretCipher(new byte[]{1});
        c.setSecretIv(new byte[]{2});
        return c;
    }
}
