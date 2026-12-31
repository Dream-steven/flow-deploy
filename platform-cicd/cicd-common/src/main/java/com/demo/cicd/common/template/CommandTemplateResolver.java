package com.demo.cicd.common.template;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 命令模板解析：{{VAR}} 整串替换 → String[]（不经过 shell）。
 */
public final class CommandTemplateResolver {

    private static final Pattern VAR = Pattern.compile("\\{\\{([A-Z][A-Z0-9_]{0,63})}}");
    private static final Pattern VAR_NAME = Pattern.compile("^[A-Z][A-Z0-9_]{0,63}$");
    private static final Pattern SHELL_META = Pattern.compile("[|>;&`]|&&|\\$\\(|\\|");

    private CommandTemplateResolver() {
    }

    /**
     * 解析模板为命令行参数数组。
     *
     * @param template  模板字符串
     * @param variables 变量表（key → value）
     * @return 切分后的参数数组
     */
    public static String[] resolve(String template, Map<String, String> variables) {
        if (template == null || template.isBlank()) {
            throw new BizException(ErrorCode.STAGE_3106, "命令模板为空");
        }
        // 语法校验：禁止 shell 元字符
        if (SHELL_META.matcher(template).find()) {
            throw new BizException(ErrorCode.STAGE_3107, "模板含 shell 元字符");
        }

        Matcher matcher = VAR.matcher(template);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!VAR_NAME.matcher(name).matches()) {
                throw new BizException(ErrorCode.STAGE_3107, "变量名非法: " + name);
            }
            String value = variables.get(name);
            if (value == null) {
                throw new BizException(ErrorCode.STAGE_3106, "变量未定义: " + name);
            }
            sb.append(template, last, matcher.start()).append(value);
            last = matcher.end();
        }
        sb.append(template.substring(last));

        String resolved = sb.toString();
        // 未闭合占位符校验
        if (resolved.contains("{{") || resolved.contains("}}")) {
            throw new BizException(ErrorCode.STAGE_3107, "占位符未闭合");
        }
        return splitArgs(resolved);
    }

    /**
     * 按空白切分，中文双引号包裹的整体保留（去引号）。
     */
    private static String[] splitArgs(String s) {
        List<String> args = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuote = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' && (i == 0 || s.charAt(i - 1) != '\\')) {
                inQuote = !inQuote;
            } else if (Character.isWhitespace(c) && !inQuote) {
                if (cur.length() > 0) {
                    args.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0) {
            args.add(cur.toString());
        }
        return args.toArray(new String[0]);
    }
}
