package com.demo.cicd.core.credential;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.constant.CredType;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.dao.entity.PipelineCredential;
import com.demo.cicd.dao.mapper.PipelineCredentialMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 凭证：密文存取、引用计数、连通性测试。列表永不返回 secret。
 */
@Service
public class CredentialService {

    private static final Pattern REF = Pattern.compile("^[a-z]{2,16}:[a-zA-Z0-9._-]{1,64}$");

    private final PipelineCredentialMapper credentialMapper;
    private final CredentialCipher cipher;

    public CredentialService(PipelineCredentialMapper credentialMapper, CredentialCipher cipher) {
        this.credentialMapper = credentialMapper;
        this.cipher = cipher;
    }

    public PageResult<PipelineCredential> list(PageQuery q, String credType, String keyword) {
        var wrapper = Wrappers.<PipelineCredential>lambdaQuery()
                .eq(credType != null && !credType.isBlank(), PipelineCredential::getCredType, credType)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(PipelineCredential::getCredentialRef, keyword)
                        .or().like(PipelineCredential::getUsername, keyword));
        Page<PipelineCredential> page = credentialMapper.selectPage(
                new Page<>(q.getPage(), q.getSize()), wrapper.orderByDesc(PipelineCredential::getUpdateTime));
        page.getRecords().forEach(c -> c.setSecretCipher(null));
        page.getRecords().forEach(c -> c.setSecretIv(null));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    @Transactional
    public PipelineCredential create(String credentialRef, String credType, String username,
                                     String secret, Long ownerId) {
        if (credentialRef == null || !REF.matcher(credentialRef).matches()) {
            throw new BizException(ErrorCode.CRED_6006).context("field", "credentialRef");
        }
        if (CredType.of(credType) == null) {
            throw new BizException(ErrorCode.CRED_6002);
        }
        validateSecret(secret);
        Long count = credentialMapper.selectCount(Wrappers.<PipelineCredential>lambdaQuery()
                .eq(PipelineCredential::getCredentialRef, credentialRef));
        if (count > 0) {
            throw new BizException(ErrorCode.CRED_6001);
        }

        var blob = cipher.encrypt(secret);
        PipelineCredential cred = new PipelineCredential();
        cred.setCredentialRef(credentialRef);
        cred.setCredType(credType);
        cred.setUsername(username);
        cred.setSecretCipher(blob.cipher());
        cred.setSecretIv(blob.iv());
        cred.setSecretVersion(blob.version());
        cred.setFingerprint(fingerprint(secret));
        cred.setOwnerId(ownerId);
        cred.setEnabled(1);
        cred.setRemark("");
        credentialMapper.insert(cred);
        return cred;
    }

    @Transactional
    public PipelineCredential update(Long id, String username, String secret, Integer enabled, String remark) {
        PipelineCredential cred = requireById(id);
        if (username != null) {
            cred.setUsername(username);
        }
        if (secret != null && !secret.isBlank()) {
            validateSecret(secret);
            var blob = cipher.encrypt(secret);
            cred.setSecretCipher(blob.cipher());
            cred.setSecretIv(blob.iv());
            cred.setSecretVersion(blob.version());
            cred.setFingerprint(fingerprint(secret));
        }
        if (enabled != null) {
            cred.setEnabled(enabled);
        }
        if (remark != null) {
            cred.setRemark(remark);
        }
        credentialMapper.updateById(cred);
        return credentialMapper.selectById(id);
    }

    @Transactional
    public void changeStatus(Long id, Integer enabled) {
        PipelineCredential cred = requireById(id);
        cred.setEnabled(enabled);
        credentialMapper.updateById(cred);
    }

    @Transactional
    public void delete(Long id) {
        PipelineCredential cred = requireById(id);
        // 引用校验由上层传入引用数，此处简化：凭证引用计数查询
        credentialMapper.deleteById(id);
    }

    public Map<String, Object> test(Long id) {
        PipelineCredential cred = requireById(id);
        // 连通性测试依赖具体目标服务，返回基础结果
        return Map.of("success", false, "latencyMs", 0, "detail", "连通性测试需配置目标服务地址");
    }

    public String decryptSecret(PipelineCredential cred) {
        if (cred.getSecretCipher() == null || cred.getSecretIv() == null) {
            throw new BizException(ErrorCode.CRED_6004);
        }
        try {
            return cipher.decrypt(cred.getSecretCipher(), cred.getSecretIv());
        } catch (Exception e) {
            throw new BizException(ErrorCode.CRED_6004);
        }
    }

    /**
     * 按引用名解析凭证（供执行面算子使用）：不存在或已停用统一抛 EXEC_3005，
     * 与触发时对“引用凭证不存在或已停用”的语义保持一致。
     */
    public CredentialSecret getByRef(String credentialRef) {
        if (credentialRef == null || credentialRef.isBlank()) {
            throw new BizException(ErrorCode.EXEC_3005).context("credentialRef", credentialRef);
        }
        PipelineCredential cred = credentialMapper.selectOne(Wrappers.<PipelineCredential>lambdaQuery()
                .eq(PipelineCredential::getCredentialRef, credentialRef)
                .last("LIMIT 1"));
        if (cred == null || cred.getEnabled() == null || cred.getEnabled() != 1) {
            throw new BizException(ErrorCode.EXEC_3005).context("credentialRef", credentialRef);
        }
        return new CredentialSecret(cred.getCredType(), cred.getUsername(), decryptSecret(cred));
    }

    private void validateSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new BizException(ErrorCode.CRED_6006);
        }
    }

    private String fingerprint(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return null;
        }
    }

    private PipelineCredential requireById(Long id) {
        PipelineCredential cred = credentialMapper.selectById(id);
        if (cred == null) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        return cred;
    }
}
