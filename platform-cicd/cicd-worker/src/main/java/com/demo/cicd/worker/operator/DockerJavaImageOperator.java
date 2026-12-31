package com.demo.cicd.worker.operator;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.BuildImageCmd;
import com.github.dockerjava.api.command.BuildImageResultCallback;
import com.github.dockerjava.api.command.PushImageCmd;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.api.model.AuthConfig;
import com.github.dockerjava.api.model.BuildResponseItem;
import com.github.dockerjava.api.model.PushResponseItem;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * docker-java（httpclient5 transport）实现：走远程 docker daemon（默认 VM 的 2375）。
 * 默认实现，可被 CLI 实现切换替代。
 */
@Component
public class DockerJavaImageOperator implements ImageOperator {

    private static final Logger log = LoggerFactory.getLogger(DockerJavaImageOperator.class);

    private final String dockerHost;

    /** 是否强制重新拉取基础镜像。内网/离线环境下 docker hub 不可达，必须用本地缓存，默认关闭。 */
    private final boolean pullBaseImage;

    public DockerJavaImageOperator(@Value("${cicd.worker.image.docker-host:tcp://localhost:2375}") String dockerHost,
                                   @Value("${cicd.worker.image.pull-base-image:false}") boolean pullBaseImage) {
        this.dockerHost = dockerHost;
        this.pullBaseImage = pullBaseImage;
    }

    @Override
    public String name() {
        return "docker-java";
    }

    @Override
    public void build(String image, String dockerfile, String contextDir,
                      Map<String, String> buildArgs, Consumer<String> sink) {
        String[] error = new String[1];
        try (DockerClient client = newClient()) {
            BuildImageCmd cmd = client.buildImageCmd()
                    .withTag(image)
                    .withBaseDirectory(new File(contextDir))
                    .withDockerfile(new File(contextDir, dockerfile))
                    .withPull(pullBaseImage);
            if (buildArgs != null) {
                buildArgs.forEach(cmd::withBuildArg);
            }
            BuildImageResultCallback cb = new BuildImageResultCallback() {
                @Override
                public void onNext(BuildResponseItem item) {
                    if (item.getStream() != null) {
                        sink.accept(item.getStream().stripTrailing());
                    }
                    if (item.isErrorIndicated() || item.getError() != null || item.getErrorDetail() != null) {
                        error[0] = item.getErrorDetail() != null
                                ? item.getErrorDetail().getMessage()
                                : String.valueOf(item.getError());
                    }
                }
            };
            cmd.exec(cb);
            cb.awaitCompletion();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.STAGE_3108, "镜像构建被中断");
        } catch (Exception e) {
            String msg = error[0] != null ? error[0] : e.getMessage();
            throw new BizException(ErrorCode.STAGE_3108, "镜像构建失败: " + msg);
        }
        if (error[0] != null) {
            throw new BizException(ErrorCode.STAGE_3108, "镜像构建失败: " + error[0]);
        }
    }

    @Override
    public void push(String image, String username, String password, Consumer<String> sink) {
        String[] error = new String[1];
        CountDownLatch done = new CountDownLatch(1);
        try (DockerClient client = newClient()) {
            PushImageCmd cmd = client.pushImageCmd(image);
            if (username != null && !username.isBlank()) {
                cmd.withAuthConfig(new AuthConfig().withUsername(username).withPassword(password));
            }
            ResultCallback<PushResponseItem> cb = new ResultCallback.Adapter<>() {
                @Override
                public void onNext(PushResponseItem item) {
                    if (item.getStatus() != null) {
                        sink.accept((item.getId() == null ? "" : item.getId() + " ") + item.getStatus());
                    }
                    if (item.isErrorIndicated() || item.getErrorDetail() != null) {
                        error[0] = item.getErrorDetail() != null
                                ? item.getErrorDetail().getMessage()
                                : item.getStatus();
                    }
                }

                @Override
                public void onError(Throwable throwable) {
                    error[0] = throwable.getMessage();
                    done.countDown();
                }

                @Override
                public void onComplete() {
                    done.countDown();
                }
            };
            cmd.exec(cb);
            if (!done.await(10, TimeUnit.MINUTES)) {
                throw new BizException(ErrorCode.STAGE_3105, "镜像推送超时");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.STAGE_3108, "镜像推送被中断");
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            String msg = error[0] != null ? error[0] : e.getMessage();
            throw new BizException(ErrorCode.STAGE_3108, "镜像推送失败: " + msg);
        }
        if (error[0] != null) {
            throw new BizException(ErrorCode.STAGE_3108, "镜像推送失败: " + error[0]);
        }
    }

    @Override
    public boolean exists(String image) {
        try (DockerClient client = newClient()) {
            client.inspectImageCmd(image).exec();
            return true;
        } catch (NotFoundException e) {
            return false;
        } catch (Exception e) {
            log.warn("镜像存在性检查失败 image={} err={}", image, e.getMessage());
            return false;
        }
    }

    private DockerClient newClient() {
        DockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                .withDockerHost(dockerHost)
                .build();
        DockerHttpClient httpClient = new ApacheDockerHttpClient.Builder()
                .dockerHost(config.getDockerHost())
                .build();
        return DockerClientImpl.getInstance(config, httpClient);
    }
}
