package com.demo.cicd.worker.operator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 镜像算子选择器验收：CLI 回退开关可切换。
 */
class ImageOperatorSelectorTest {

    @Test
    void defaultsToJava() {
        var java = mock(DockerJavaImageOperator.class);
        var cli = mock(CliImageOperator.class);
        var selector = new ImageOperatorSelector(java, cli, "java");
        assertThat(selector.select()).isSameAs(java);
    }

    @Test
    void switchesToCli() {
        var java = mock(DockerJavaImageOperator.class);
        var cli = mock(CliImageOperator.class);
        var selector = new ImageOperatorSelector(java, cli, "cli");
        assertThat(selector.select()).isSameAs(cli);
    }
}
