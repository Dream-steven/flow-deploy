package com.demo.cicd.api.security;

import com.demo.cicd.common.util.HmacUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 内部接口 HMAC 校验：时间窗 ±5 分钟，支持双密钥轮换。
 * 签名覆盖 workerId + timestamp + bodySha256。
 */
@Component
public class HmacValidator {

    private static final long WINDOW_SECONDS = 300;

    private final String secret;
    private final String secret2;

    public HmacValidator(@Value("${cicd.service.hmac.secret:}") String secret,
                         @Value("${cicd.service.hmac.secret2:}") String secret2) {
        this.secret = secret;
        this.secret2 = secret2;
    }

    public boolean validate(String workerId, String timestamp, String signature, String body) {
        if (workerId == null || workerId.isBlank() || timestamp == null || signature == null) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        long now = System.currentTimeMillis() / 1000;
        if (Math.abs(now - ts) > WINDOW_SECONDS) {
            return false;
        }
        String bodySha = HmacUtils.sha256Hex(body == null ? "" : body);
        if (HmacUtils.constantTimeEquals(HmacUtils.sign(secret, workerId, ts, bodySha), signature)) {
            return true;
        }
        return secret2 != null && !secret2.isBlank()
                && HmacUtils.constantTimeEquals(HmacUtils.sign(secret2, workerId, ts, bodySha), signature);
    }
}
