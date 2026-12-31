package com.demo.cicd.worker.executor;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 命令模板解析验收：缺失变量即失败 STAGE_3106；有占位符才解析。
 */
class StageContextTemplateTest {

    private StageContext ctx(Map<String, String> vars) {
        return new StageContext(1L, 2L, "demo", "test", 3, "FETCH",
                vars, Map.of(), "./workdir", 15);
    }

    @Test
    void missingVariableThrows3106() {
        StageContext ctx = ctx(new HashMap<>());
        assertThatThrownBy(() -> ctx.resolveTemplate("https://git/{{PIPELINE_KEY}}.git"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.STAGE_3106);
    }

    @Test
    void resolvesVariable() {
        StageContext ctx = ctx(new HashMap<>(Map.of("PIPELINE_KEY", "demo")));
        assertThat(ctx.resolveTemplate("https://git/{{PIPELINE_KEY}}.git"))
                .isEqualTo("https://git/demo.git");
    }

    @Test
    void plainTextPassthrough() {
        StageContext ctx = ctx(new HashMap<>());
        assertThat(ctx.resolveTemplate("https://gitee.com/a/b.git"))
                .isEqualTo("https://gitee.com/a/b.git");
    }
}
