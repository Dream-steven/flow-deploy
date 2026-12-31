package com.demo.cicd.worker.log;

import java.util.regex.Pattern;

/**
 * 日志脱敏：Worker 出口执行，键值型/头部型/格式型三类规则。
 */
public final class MaskUtil {

    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)(password|passwd|pwd|token|secret|accessKey)\\s*[:=]\\s*[^\\s,;\"']+");
    private static final Pattern AUTHORIZATION = Pattern.compile(
            "(?i)(authorization|cookie)\\s*[:=]\\s*[^\\s,;\"']+");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])1[3-9]\\d{9}(?![0-9])");
    private static final Pattern ID_CARD = Pattern.compile("(?<![0-9])\\d{15}|\\d{18}(?![0-9])");
    private static final Pattern BANK_CARD = Pattern.compile("(?<![0-9])\\d{16,19}(?![0-9])");

    private MaskUtil() {
    }

    public static String mask(String line) {
        if (line == null) {
            return null;
        }
        String out = KEY_VALUE.matcher(line).replaceAll(m -> maskKeyValue(m.group()));
        out = AUTHORIZATION.matcher(out).replaceAll(m -> maskKeyValue(m.group()));
        out = PHONE.matcher(out).replaceAll(m -> m.group().substring(0, 3) + "****" + m.group().substring(7));
        out = ID_CARD.matcher(out).replaceAll("***");
        out = BANK_CARD.matcher(out).replaceAll(m -> m.group().substring(0, 4) + "****" + m.group().substring(m.group().length() - 4));
        return out;
    }

    private static String maskKeyValue(String kv) {
        int idx = kv.indexOf('=');
        if (idx < 0) {
            idx = kv.indexOf(':');
        }
        if (idx < 0) {
            return kv;
        }
        return kv.substring(0, idx + 1) + "***";
    }
}
