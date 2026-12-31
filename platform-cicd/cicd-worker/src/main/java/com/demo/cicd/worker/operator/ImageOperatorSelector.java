package com.demo.cicd.worker.operator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 镜像算子选择器：{@code cicd.worker.image.mode=java|cli} 切换实现（CLI 回退开关）。
 */
@Component
public class ImageOperatorSelector {

    private final DockerJavaImageOperator dockerJava;
    private final CliImageOperator cli;
    private final String mode;

    public ImageOperatorSelector(DockerJavaImageOperator dockerJava,
                                 CliImageOperator cli,
                                 @Value("${cicd.worker.image.mode:java}") String mode) {
        this.dockerJava = dockerJava;
        this.cli = cli;
        this.mode = mode;
    }

    public ImageOperator select() {
        return "cli".equalsIgnoreCase(mode) ? cli : dockerJava;
    }
}
