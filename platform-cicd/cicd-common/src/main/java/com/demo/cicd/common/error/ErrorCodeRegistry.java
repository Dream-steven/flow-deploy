package com.demo.cicd.common.error;

import java.util.HashSet;
import java.util.Set;

/**
 * 启动期自检：重复码、段位越界、alias 冲突。
 */
public final class ErrorCodeRegistry {

    private ErrorCodeRegistry() {
    }

    /**
     * 校验错误码表一致性，返回错误信息（空集合表示通过）。
     */
    public static Set<String> validate() {
        Set<String> errors = new HashSet<>();
        Set<String> codes = new HashSet<>();
        Set<String> legacyCodes = new HashSet<>();

        for (ErrorCode ec : ErrorCode.values()) {
            String code = ec.name();
            if (!codes.add(code)) {
                errors.add("重复错误码: " + code);
            }
            int segment = segment(code);
            if (segment < 0) {
                errors.add("错误码段位非法: " + code);
            }
            if (ec.getLegacyCode() != null) {
                if (!legacyCodes.add(ec.getLegacyCode())) {
                    errors.add("alias 冲突: " + ec.getLegacyCode());
                }
            }
        }
        return errors;
    }

    private static int segment(String code) {
        String num = code.substring(code.indexOf('_') + 1);
        try {
            return Integer.parseInt(num) / 100;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
