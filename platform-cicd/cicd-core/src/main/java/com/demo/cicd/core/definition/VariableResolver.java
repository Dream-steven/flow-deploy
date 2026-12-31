package com.demo.cicd.core.definition;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.template.BuiltinVariables;
import com.demo.cicd.core.definition.model.ExecVariable;
import com.demo.cicd.core.definition.model.PipelineVariable;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 变量三层覆盖（执行级 &gt; 流水线级 &gt; 平台级）+ 命名校验 + 脱敏预览。
 */
@Component
public class VariableResolver {

    private static final Pattern NAME = Pattern.compile("^[A-Z][A-Z0-9_]{0,63}$");

    public void validateName(String name) {
        if (name == null || !NAME.matcher(name).matches() || BuiltinVariables.isBuiltin(name)) {
            throw new BizException(ErrorCode.PIPE_2007).context("field", "var.name");
        }
    }

    public void validatePipelineVars(List<PipelineVariable> vars) {
        if (vars == null) {
            return;
        }
        for (PipelineVariable v : vars) {
            validateName(v.getKey());
        }
    }

    /**
     * 合并三层变量，返回最终变量表。
     */
    public Map<String, String> resolve(List<Map<String, String>> platformVars,
                                       List<PipelineVariable> pipelineVars,
                                       List<ExecVariable> execVars) {
        Map<String, String> result = new LinkedHashMap<>();
        apply(result, platformVars);
        if (pipelineVars != null) {
            pipelineVars.forEach(v -> result.put(v.getKey(), v.getValue()));
        }
        if (execVars != null) {
            execVars.forEach(v -> result.put(v.getKey(), v.getValue()));
        }
        return result;
    }

    private void apply(Map<String, String> target, List<Map<String, String>> vars) {
        if (vars == null) {
            return;
        }
        for (Map<String, String> v : vars) {
            target.put(v.get("key"), v.get("value"));
        }
    }
}
