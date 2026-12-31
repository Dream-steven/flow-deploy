package com.demo.cicd.common.crypto;

import java.util.Collection;

/**
 * 按“值”脱敏：将文本中出现的敏感值替换为 ****，避免按变量名失效。
 */
public final class SecretMasker {

    public static final String MASK = "****";

    private SecretMasker() {
    }

    public static String mask(String text, Collection<String> secrets) {
        if (text == null || secrets == null || secrets.isEmpty()) {
            return text;
        }
        String result = text;
        for (String s : secrets) {
            if (s != null && !s.isBlank()) {
                result = result.replace(s, MASK);
            }
        }
        return result;
    }
}
