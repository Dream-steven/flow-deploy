package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;

import java.util.List;
import java.util.Map;

/**
 * 阶段执行上下文。
 *
 * <p>{@code variables} 是同一执行内所有阶段共享的可变 Map：算子把产出
 * （COMMIT_SHA / BRANCH / ARTIFACT_PATH 等）写回该表，供下游阶段读取。</p>
 */
public record StageContext(
        Long executionId,
        Long pipelineId,
        String pipelineKey,
        String envCode,
        Integer buildNo,
        String stageCode,
        Map<String, String> variables,
        Map<String, Object> params,
        String workDir,
        int timeoutMinutes
) {
    public StageCode stage() {
        return StageCode.of(stageCode);
    }

    /** 读变量（未定义返回 null）。 */
    public String var(String name) {
        return variables.get(name);
    }

    /** 回传变量：算子产出写回共享变量表。 */
    public void putVar(String name, String value) {
        variables.put(name, value);
    }

    /** 读阶段参数（未定义返回 null）。 */
    public Object param(String key) {
        return params == null ? null : params.get(key);
    }

    public String paramStr(String key) {
        Object o = param(key);
        return o == null ? null : String.valueOf(o);
    }

    public String paramStr(String key, String def) {
        String v = paramStr(key);
        return v == null || v.isBlank() ? def : v;
    }

    public int paramInt(String key, int def) {
        Object o = param(key);
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    @SuppressWarnings("unchecked")
    public List<String> paramList(String key) {
        Object o = param(key);
        if (o instanceof List<?> l) {
            return l.stream().map(String::valueOf).toList();
        }
        return null;
    }

    /** 读 object 类型阶段参数为 Map&lt;String,String&gt;（如 buildArgs / env）。 */
    public Map<String, String> paramMap(String key) {
        Object o = param(key);
        if (!(o instanceof Map<?, ?> m)) {
            return null;
        }
        Map<String, String> out = new java.util.LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
        return out;
    }

    /**
     * 解析含 {{VAR}} 的字符串参数（缺失变量即抛 STAGE_3106）。
     * 无占位符时原样返回，避免无谓切分。
     */
    public String resolveTemplate(String template) {
        if (template == null) {
            return null;
        }
        if (!template.contains("{{")) {
            return template;
        }
        String[] args = com.demo.cicd.common.template.CommandTemplateResolver.resolve(template, variables);
        return String.join(" ", args);
    }

    public long timeoutSeconds() {
        return Math.max(1, (long) timeoutMinutes) * 60L;
    }

    /** 统一工作区路径：同一执行的所有阶段共用，FETCH 产出的代码被 PACKAGE/镜像阶段消费。 */
    public String workspace() {
        return workDir + "/" + executionId + "/workspace";
    }

    /** 阶段日志目录（与 ExecutionConsumer 的分片日志目录一致）。 */
    public String stageDir() {
        return workDir + "/" + executionId + "/" + stageCode;
    }
}
