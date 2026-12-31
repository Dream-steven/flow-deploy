package com.demo.cicd.worker.consumer;

import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.LogCmdMessage;
import com.demo.cicd.core.queue.payload.LogDataMessage;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import com.demo.cicd.worker.log.MaskUtil;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.LogContainerCmd;
import com.github.dockerjava.api.model.Frame;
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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 服务日志会话消费者：docker logs 首屏 + 跟随，50 行或 200ms 批量回传。
 */
@Component
public class LogSessionConsumer {

    private static final Logger log = LoggerFactory.getLogger(LogSessionConsumer.class);

    private final Map<String, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final MessagePublisher publisher;
    private final ServiceInstanceMapper instanceMapper;
    private final String dockerHost;

    public LogSessionConsumer(MessagePublisher publisher,
                              ServiceInstanceMapper instanceMapper,
                              @Value("${cicd.worker.image.docker-host:tcp://localhost:2375}") String dockerHost) {
        this.publisher = publisher;
        this.instanceMapper = instanceMapper;
        this.dockerHost = dockerHost;
    }

    @RabbitListener(queues = "service.log.cmd.queue")
    public void onCmd(LogCmdMessage msg) {
        if (msg.isCancel()) {
            AtomicBoolean flag = cancelFlags.get(msg.getSessionId());
            if (flag != null) {
                flag.set(true);
            }
            return;
        }
        AtomicBoolean flag = new AtomicBoolean(false);
        cancelFlags.put(msg.getSessionId(), flag);
        executor.submit(() -> follow(msg, flag));
    }

    private void follow(LogCmdMessage msg, AtomicBoolean cancel) {
        ServiceInstance svc = instanceMapper.selectById(msg.getServiceId());
        if (svc == null) {
            sendError(msg.getSessionId(), "服务不存在");
            return;
        }
        String container = svc.getTargetRef();
        int tail = msg.getLines() == null ? 500 : Math.min(msg.getLines(), 5000);
        AtomicLong seq = new AtomicLong(0);
        try (DockerClient client = newClient()) {
            List<LogDataMessage> batch = new ArrayList<>();
            long[] batchStart = {System.currentTimeMillis()};
            LogContainerCmd cmd = client.logContainerCmd(container)
                    .withStdOut(true)
                    .withStdErr(true)
                    .withTail(tail)
                    .withFollowStream(true);

            cmd.exec(new ResultCallback.Adapter<Frame>() {
                @Override
                public void onNext(Frame frame) {
                    String line = new String(frame.getPayload(), StandardCharsets.UTF_8);
                    if (line.endsWith("\n")) {
                        line = line.substring(0, line.length() - 1);
                    }
                    if (line.isBlank()) {
                        return;
                    }
                    LogDataMessage d = new LogDataMessage();
                    d.setSessionId(msg.getSessionId());
                    d.setType("log");
                    d.setSeq(seq.incrementAndGet());
                    d.setTs(String.valueOf(System.currentTimeMillis()));
                    d.setLine(MaskUtil.mask(line));
                    synchronized (batch) {
                        batch.add(d);
                    }
                    if (batch.size() >= 50 || System.currentTimeMillis() - batchStart[0] >= 200) {
                        flush(msg.getSessionId(), batch);
                        batchStart[0] = System.currentTimeMillis();
                    }
                }

                @Override
                public void onComplete() {
                    flush(msg.getSessionId(), batch);
                    sendEnd(msg.getSessionId(), "completed");
                }

                @Override
                public void onError(Throwable throwable) {
                    sendError(msg.getSessionId(), throwable == null ? "日志流中断" : throwable.getMessage());
                }
            }).awaitCompletion();
        } catch (Exception e) {
            if (!cancel.get()) {
                sendError(msg.getSessionId(), e.getMessage());
            } else {
                sendEnd(msg.getSessionId(), "stopped");
            }
        } finally {
            cancelFlags.remove(msg.getSessionId());
        }
    }

    private synchronized void flush(String sessionId, List<LogDataMessage> batch) {
        synchronized (batch) {
            for (LogDataMessage d : batch) {
                publisher.publishLogData(d);
            }
            batch.clear();
        }
    }

    private void sendEnd(String sessionId, String reason) {
        LogDataMessage d = new LogDataMessage();
        d.setSessionId(sessionId);
        d.setType("end");
        d.setReason(reason);
        publisher.publishLogData(d);
    }

    private void sendError(String sessionId, String message) {
        LogDataMessage d = new LogDataMessage();
        d.setSessionId(sessionId);
        d.setType("error");
        d.setReason(message);
        publisher.publishLogData(d);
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
