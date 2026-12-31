package com.demo.cicd.worker.consumer;

import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.queue.payload.OpsCmdMessage;
import com.demo.cicd.core.queue.payload.OpsResultMessage;
import com.demo.cicd.worker.collect.InternalApiClient;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 服务运维操作消费者：执行 docker restart/stop/start 后回传结果。
 */
@Component
public class OpsConsumer {

    private static final Logger log = LoggerFactory.getLogger(OpsConsumer.class);

    private final InternalApiClient apiClient;
    private final String dockerHost;

    public OpsConsumer(InternalApiClient apiClient,
                       @Value("${cicd.worker.image.docker-host:tcp://localhost:2375}") String dockerHost) {
        this.apiClient = apiClient;
        this.dockerHost = dockerHost;
    }

    @RabbitListener(queues = "service.ops.cmd.queue")
    public void onOps(OpsCmdMessage msg) {
        String container = msg.getTargetRef() != null && !msg.getTargetRef().isBlank()
                ? msg.getTargetRef() : msg.getContainerName();
        OpsResultMessage result = new OpsResultMessage();
        result.setRequestId(msg.getRequestId());
        try (DockerClient client = newClient()) {
            switch (msg.getOperation()) {
                case "restart" -> client.restartContainerCmd(container).exec();
                case "stop" -> client.stopContainerCmd(container).exec();
                case "start" -> client.startContainerCmd(container).exec();
                default -> throw new IllegalArgumentException("不支持的操作 " + msg.getOperation());
            }
            result.setResult(1);
            result.setMessage("操作成功");
        } catch (Exception e) {
            log.warn("服务操作失败 requestId={} operation={} container={} err={}",
                    msg.getRequestId(), msg.getOperation(), container, e.getMessage());
            result.setResult(2);
            result.setMessage("操作失败: " + e.getMessage());
        }
        result.setFinishTime(TimeUtils.iso(TimeUtils.now()));
        apiClient.reportOpsResult(result);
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
