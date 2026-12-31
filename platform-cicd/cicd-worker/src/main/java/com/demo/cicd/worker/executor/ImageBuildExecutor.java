package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.ImageOperator;
import com.demo.cicd.worker.operator.ImageOperatorSelector;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

/**
 * IMAGE_BUILD：真实镜像构建（走远程 docker daemon）。
 *
 * <p>构建前先做「最小化 context」：docker-java 不识别 .dockerignore，若直接把整个
 * workspace 当 context 会把 .git/frontend/src 等无关内容打成 tar 上传到远程 daemon，
 * 大仓库极易拖慢甚至超时。这里只把 Dockerfile 与 PACKAGE 回传的产物（ARTIFACT_PATH）
 * 复制到 staging 目录，再以 staging 作为 build context。</p>
 */
@Component
public class ImageBuildExecutor implements StageExecutor {

    private final ImageOperatorSelector selector;

    public ImageBuildExecutor(ImageOperatorSelector selector) {
        this.selector = selector;
    }

    @Override
    public StageCode supports() {
        return StageCode.IMAGE_BUILD;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        String image = ctx.var("IMAGE");
        if (image == null || image.isBlank()) {
            throw new BizException(ErrorCode.STAGE_3106, "变量未定义: IMAGE");
        }
        String dockerfile = ctx.paramStr("dockerfile", "Dockerfile");
        String contextDir = ctx.paramStr("contextDir", ".");
        Map<String, String> buildArgs = ctx.paramMap("buildArgs");

        String fullContext = new File(contextDir).isAbsolute()
                ? contextDir
                : ctx.workspace() + "/" + contextDir;

        ImageOperator op = selector.select();
        String context = stageMinimalContext(ctx, fullContext, dockerfile, log);
        log.out("镜像构建开始 image=" + image + " context=" + context + " via " + op.name());
        op.build(image, "Dockerfile", context, buildArgs, log::out);
        log.out("镜像构建完成 " + image);
    }

    /**
     * 生成最小 build context：{@code context/target/<artifact>} + {@code context/Dockerfile}。
     * 若拿不到 ARTIFACT_PATH（非 Java 产物类项目），回退到原 workspace context，行为不变。
     */
    private String stageMinimalContext(StageContext ctx, String fullContext, String dockerfile, LogWriter log) {
        String artifact = ctx.var("ARTIFACT_PATH");
        File sourceDockerfile = new File(fullContext, dockerfile);
        if (artifact == null || artifact.isBlank() || !Files.isRegularFile(Path.of(artifact))
                || !sourceDockerfile.isFile()) {
            log.out("未发现 ARTIFACT_PATH 或 Dockerfile，按完整 context 构建: " + fullContext);
            return fullContext;
        }

        File staging = new File(ctx.stageDir(), "context");
        deleteRecursively(staging.toPath());
        try {
            Path target = staging.toPath().resolve("target");
            Files.createDirectories(target);
            String jarName = Path.of(artifact).getFileName().toString();
            Files.copy(Path.of(artifact), target.resolve(jarName), StandardCopyOption.REPLACE_EXISTING);
            Files.copy(sourceDockerfile.toPath(), staging.toPath().resolve("Dockerfile"),
                    StandardCopyOption.REPLACE_EXISTING);
            log.out("已生成最小镜像上下文 artifact=" + jarName);
            return staging.getAbsolutePath();
        } catch (Exception e) {
            log.err("生成最小镜像上下文失败，回退完整 context: " + e.getMessage());
            return fullContext;
        }
    }

    private void deleteRecursively(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        } catch (Exception ignored) {
            // 清理失败不影响后续（staging 会被覆盖重建）
        }
    }
}
