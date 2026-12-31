package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.MavenOperator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * REVIEW：轻量静态分析（替代 SonarQube 服务）。工具来自 params.tool，
 * 支持 PMD / CHECKSTYLE / SPOTBUGS；NONE 跳过；遗留的 SONAR 回退到默认轻量工具。
 */
@Component
public class ReviewExecutor implements StageExecutor {

    private final MavenOperator mavenOperator;
    private final String defaultTool;

    public ReviewExecutor(MavenOperator mavenOperator,
                          @Value("${cicd.worker.review.tool:pmd}") String defaultTool) {
        this.mavenOperator = mavenOperator;
        this.defaultTool = defaultTool;
    }

    @Override
    public StageCode supports() {
        return StageCode.REVIEW;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        String tool = ctx.paramStr("tool", defaultTool);
        if (tool == null || tool.isBlank() || "NONE".equalsIgnoreCase(tool) || "OFF".equalsIgnoreCase(tool)) {
            log.out("静态分析已跳过（tool=" + (tool == null ? "NONE" : tool) + "）");
            return;
        }
        if ("SONAR".equalsIgnoreCase(tool)) {
            log.err("SonarQube 服务未部署，REVIEW 回退为本地轻量静态分析(" + defaultTool + ")");
            tool = defaultTool;
        }

        List<String> goals = goalsFor(tool);
        log.out("静态分析开始 tool=" + tool.toUpperCase());
        mavenOperator.runGoals(ctx, log, goals, tool.toUpperCase() + " 静态检查");
        log.out("静态分析通过 tool=" + tool.toUpperCase());
    }

    private List<String> goalsFor(String tool) {
        // 轻量静态分析默认只生成报告、不设质量门禁（pmd:pmd / checkstyle:checkstyle），
        // 避免真实仓库大量既有告警把流水线卡死；需要硬门禁时再切 :check 目标。
        // 多模块 reactor 下单独目标（pmd:pmd 等）不会安装模块间依赖，需先 install 再分析。
        return switch (tool.trim().toUpperCase()) {
            case "PMD" -> List.of("install", "-DskipTests",
                    "org.apache.maven.plugins:maven-pmd-plugin:3.22.0:pmd");
            case "CHECKSTYLE" -> List.of("install", "-DskipTests",
                    "org.apache.maven.plugins:maven-checkstyle-plugin:3.3.1:checkstyle");
            case "SPOTBUGS" -> List.of("install", "-DskipTests",
                    "com.github.spotbugs:spotbugs-maven-plugin:4.8.6.0:spotbugs");
            default -> throw new BizException(ErrorCode.STAGE_3108, "未知 REVIEW 工具: " + tool);
        };
    }
}
