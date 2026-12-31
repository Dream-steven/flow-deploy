package com.demo.cicd.worker.operator;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.executor.ProcessRunner;
import com.demo.cicd.worker.executor.StageContext;
import com.demo.cicd.worker.log.LogWriter;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Maven 构建算子：流式执行 mvn goals，识别 BUILD FAILURE/ERROR，回传 ARTIFACT_PATH。
 *
 * <p>P0 仅支持 MAVEN；GRADLE/NPM 后续补充。</p>
 */
@Component
public class MavenOperator {

    public void build(StageContext ctx, LogWriter log) {
        String tool = ctx.paramStr("tool", "MAVEN");
        if (!"MAVEN".equalsIgnoreCase(tool)) {
            throw new BizException(ErrorCode.STAGE_3108, "PACKAGE 工具暂仅支持 MAVEN，收到: " + tool);
        }
        List<String> goals = ctx.paramList("goals");
        if (goals == null || goals.isEmpty()) {
            throw new BizException(ErrorCode.STAGE_3106, "变量未定义: goals");
        }
        String workspace = ctx.workspace();
        requireWorkspace(workspace);

        log.out("Maven 构建开始 goals=" + goals);
        runGoals(ctx, log, goals, "Maven 构建");

        String artifact = resolveArtifact(ctx, workspace);
        ctx.putVar("ARTIFACT_PATH", artifact);
        log.out("Maven 构建成功 artifact=" + artifact);
    }

    /** 通用 mvn goals 执行（供 PACKAGE 与 REVIEW 静态分析复用），失败即抛。 */
    public void runGoals(StageContext ctx, LogWriter log, List<String> goals, String stepName) {
        String workspace = ctx.workspace();
        requireWorkspace(workspace);
        List<String> command = mvnCommand(goals);
        StringBuilder tail = new StringBuilder();
        LineTail outTail = new LineTail(tail), errTail = new LineTail(tail);

        int code = ProcessRunner.run(command.toArray(new String[0]), workspace, ctx.timeoutSeconds(),
                line -> {
                    outTail.push(line);
                    log.out(line);
                },
                line -> {
                    errTail.push(line);
                    log.err(line);
                });

        if (code == -1) {
            throw new BizException(ErrorCode.STAGE_3105, stepName + "超时");
        }
        if (code != 0) {
            throw new BizException(ErrorCode.STAGE_3108, stepName + "失败 exit=" + code + " " + tail);
        }
    }

    private void requireWorkspace(String workspace) {
        if (!Files.isDirectory(Path.of(workspace))) {
            throw new BizException(ErrorCode.STAGE_3108, "工作区不存在，请先完成代码拉取: " + workspace);
        }
    }

    private List<String> mvnCommand(List<String> goals) {
        List<String> cmd = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            cmd.add("cmd.exe");
            cmd.add("/c");
        }
        cmd.add("mvn");
        cmd.addAll(goals);
        return cmd;
    }

    private String resolveArtifact(StageContext ctx, String workspace) {
        String configured = ctx.paramStr("artifactPath");
        if (configured != null && !configured.isBlank()) {
            Path p = Path.of(configured);
            return p.isAbsolute() ? configured : workspace + "/" + configured;
        }
        // 未指定则取 target 下最大的（非 original-）jar
        File target = new File(workspace, "target");
        if (!target.isDirectory()) {
            return workspace + "/target";
        }
        try (Stream<Path> s = Files.list(target.toPath())) {
            return s.filter(p -> p.toString().endsWith(".jar"))
                    .filter(p -> !p.getFileName().toString().startsWith("original-"))
                    .max((a, b) -> Long.compare(a.toFile().length(), b.toFile().length()))
                    .map(Path::toString)
                    .orElse(workspace + "/target");
        } catch (Exception e) {
            return workspace + "/target";
        }
    }

    /** 滚动保留末尾若干行，用于失败时回显关键错误。 */
    private static final class LineTail {
        private final StringBuilder sink;
        private final StringBuilder buf = new StringBuilder();

        LineTail(StringBuilder sink) {
            this.sink = sink;
        }

        void push(String line) {
            buf.append(line).append('\n');
            if (buf.length() > 4096) {
                buf.delete(0, buf.length() - 2048);
            }
            if (line.contains("BUILD FAILURE") || line.contains("ERROR]") || line.contains("[ERROR]")) {
                sink.setLength(0);
                sink.append(buf);
            }
        }
    }
}
