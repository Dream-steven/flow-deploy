package com.demo.cicd.worker.operator;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.executor.ProcessRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * docker CLI 回退实现：要求 worker 所在主机装有 docker CLI，通过 -H 指向远程 daemon。
 * 由 {@code cicd.worker.image.mode=cli} 切到本实现。
 */
@Component
public class CliImageOperator implements ImageOperator {

    private final String dockerHost;

    public CliImageOperator(@Value("${cicd.worker.image.docker-host:tcp://localhost:2375}") String dockerHost) {
        this.dockerHost = dockerHost;
    }

    @Override
    public String name() {
        return "docker-cli";
    }

    @Override
    public void build(String image, String dockerfile, String contextDir,
                      Map<String, String> buildArgs, Consumer<String> log) {
        List<String> cmd = base();
        cmd.add("build");
        cmd.add("-t");
        cmd.add(image);
        if (buildArgs != null) {
            buildArgs.forEach((k, v) -> {
                cmd.add("--build-arg");
                cmd.add(k + "=" + v);
            });
        }
        if (dockerfile != null && !dockerfile.isBlank()) {
            cmd.add("-f");
            cmd.add(dockerfile);
        }
        cmd.add(contextDir);
        run(cmd, contextDir, "镜像构建失败", log);
    }

    @Override
    public void push(String image, String username, String password, Consumer<String> log) {
        List<String> cmd = base();
        cmd.add("push");
        cmd.add(image);
        run(cmd, null, "镜像推送失败", log);
    }

    @Override
    public boolean exists(String image) {
        List<String> cmd = base();
        cmd.add("image");
        cmd.add("inspect");
        cmd.add(image);
        try {
            int code = ProcessRunner.run(cmd.toArray(new String[0]), null, 60);
            return code == 0;
        } catch (BizException e) {
            return false;
        }
    }

    private List<String> base() {
        List<String> cmd = new ArrayList<>();
        cmd.add("docker");
        cmd.add("-H");
        cmd.add(dockerHost);
        return cmd;
    }

    private void run(List<String> cmd, String workDir, String failPrefix, Consumer<String> log) {
        int code = ProcessRunner.run(cmd.toArray(new String[0]), workDir, 3600, log::accept, log::accept);
        if (code == -1) {
            throw new BizException(ErrorCode.STAGE_3105, failPrefix + "超时");
        }
        if (code != 0) {
            throw new BizException(ErrorCode.STAGE_3108, failPrefix + " exit=" + code);
        }
    }
}
