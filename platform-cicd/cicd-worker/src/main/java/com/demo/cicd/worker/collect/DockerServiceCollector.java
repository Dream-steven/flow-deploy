package com.demo.cicd.worker.collect;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Docker 主机采集：一次 inspect 取状态/启动时间/重启次数/镜像，另发 HTTP 健康检查。
 */
@Component
public class DockerServiceCollector {

    private static final Logger log = LoggerFactory.getLogger(DockerServiceCollector.class);

    private final String dockerHost;
    private final HttpClient healthClient;

    public DockerServiceCollector(
            @Value("${cicd.worker.image.docker-host:tcp://localhost:2375}") String dockerHost) {
        this.dockerHost = dockerHost;
        this.healthClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    /** 采集容器原始状态；容器不存在返回 missing=true 的结果。 */
    public CollectResult inspect(String containerName) {
        try (DockerClient client = newClient()) {
            InspectContainerResponse inspect = client.inspectContainerCmd(containerName).exec();
            CollectResult r = new CollectResult();
            r.missing = false;
            InspectContainerResponse.ContainerState st = inspect.getState();
            r.status = st.getStatus();
            r.exitCode = st.getExitCode();
            r.startedAt = parse(st.getStartedAt());
            Integer rc = inspect.getRestartCount();
            r.restartCount = rc == null ? 0 : rc;
            if (inspect.getConfig() != null) {
                r.image = inspect.getConfig().getImage();
            }
            return r;
        } catch (NotFoundException e) {
            CollectResult r = new CollectResult();
            r.missing = true;
            r.status = "missing";
            return r;
        } catch (Exception e) {
            log.warn("docker inspect 失败 container={} err={}", containerName, e.getMessage());
            CollectResult r = new CollectResult();
            r.missing = true;
            r.status = "error";
            r.error = e.getMessage();
            return r;
        }
    }

    /** HTTP 健康检查：2xx/3xx 通过。 */
    public HealthResult healthCheck(String healthUrl) {
        HealthResult r = new HealthResult();
        if (healthUrl == null || healthUrl.isBlank()) {
            r.configured = false;
            return r;
        }
        r.configured = true;
        long start = System.currentTimeMillis();
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(healthUrl))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<Void> resp = healthClient.send(req, HttpResponse.BodyHandlers.discarding());
            r.code = resp.statusCode();
            r.latencyMs = (int) (System.currentTimeMillis() - start);
            r.passed = resp.statusCode() >= 200 && resp.statusCode() < 400;
        } catch (Exception e) {
            r.latencyMs = (int) (System.currentTimeMillis() - start);
            r.passed = false;
            r.error = e.getMessage();
        }
        return r;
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

    private LocalDateTime parse(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(iso), ZoneId.systemDefault());
        } catch (Exception e) {
            return null;
        }
    }

    /** 容器原始采集结果。 */
    public static class CollectResult {
        public boolean missing;
        public String status;
        public Integer exitCode;
        public LocalDateTime startedAt;
        public int restartCount;
        public String image;
        public String error;
    }

    /** 健康检查结果。 */
    public static class HealthResult {
        public boolean configured;
        public boolean passed;
        public Integer code;
        public Integer latencyMs;
        public String error;
    }
}
