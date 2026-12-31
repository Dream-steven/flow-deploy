package com.demo.cicd.worker.collect;

import com.demo.cicd.common.dto.ServiceCollectItem;
import com.demo.cicd.common.dto.ServiceManifest;
import com.demo.cicd.common.dto.ServiceManifestItem;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 采集调度：定时拉清单 → Docker 采集 → 归一化 → 批量上报。
 * 采集由 Worker 独立定时任务执行，与构建任务线程池隔离。
 */
@Component
public class ServiceCollectScheduler {

    private static final Logger log = LoggerFactory.getLogger(ServiceCollectScheduler.class);

    private final InternalApiClient apiClient;
    private final DockerServiceCollector collector;
    private final ServiceStatusNormalizer normalizer;
    private final ConfigService configService;
    private final String workerTag;

    private final AtomicLong manifestVersion = new AtomicLong(0);
    private volatile List<ServiceManifestItem> cachedManifest = List.of();

    public ServiceCollectScheduler(InternalApiClient apiClient,
                                   DockerServiceCollector collector,
                                   ServiceStatusNormalizer normalizer,
                                   ConfigService configService,
                                   @Value("${cicd.worker.tag:docker-worker-1}") String workerTag) {
        this.apiClient = apiClient;
        this.collector = collector;
        this.normalizer = normalizer;
        this.configService = configService;
        this.workerTag = workerTag;
    }

    @Scheduled(fixedDelay = 30_000)
    public void collect() {
        try {
            refreshManifest();
        } catch (Exception e) {
            log.warn("拉取服务清单失败 err={}", e.getMessage());
            return;
        }
        if (cachedManifest.isEmpty()) {
            return;
        }
        int backoffThreshold = configService.getInt("service.collect.backoff-threshold", 3);
        int backoffMaxSeconds = configService.getInt("service.collect.backoff-max-seconds", 300);
        long now = System.currentTimeMillis() / 1000;

        List<ServiceCollectItem> items = new ArrayList<>();
        for (ServiceManifestItem svc : cachedManifest) {
            if (svc.getEnabled() == null || svc.getEnabled() != 1) {
                continue;
            }
            if (normalizer.shouldSkip(svc.getId(), now, backoffThreshold, backoffMaxSeconds)) {
                continue;
            }
            DockerServiceCollector.CollectResult cr = collector.inspect(svc.getTargetRef());
            DockerServiceCollector.HealthResult hc = collector.healthCheck(svc.getHealthUrl());
            ServiceStatusNormalizer.Result norm = normalizer.normalize(svc.getId(), cr, hc);
            normalizer.recordAttempt(svc.getId(), !cr.missing, backoffThreshold, backoffMaxSeconds);

            ServiceCollectItem item = new ServiceCollectItem();
            item.setServiceId(svc.getId());
            item.setServiceCode(svc.getServiceCode());
            item.setEnvCode(svc.getEnvCode());
            item.setStatus(norm.status);
            item.setImage(cr.image);
            item.setRestartCount(cr.restartCount);
            item.setStartedAt(cr.startedAt);
            item.setHealthCode(hc.code);
            item.setHealthLatencyMs(hc.latencyMs);
            item.setDetail(norm.detail);
            item.setCollectedAt(TimeUtils.now());
            item.setHealthFailStreak(norm.healthFailStreak);
            items.add(item);
        }
        reportInBatches(items);
    }

    private void refreshManifest() {
        ServiceManifest manifest = apiClient.fetchManifest(workerTag, manifestVersion.get());
        if (manifest == null) {
            return;
        }
        if (manifest.getVersion() != manifestVersion.get() || manifest.getServices() == null
                || !manifest.getServices().isEmpty()) {
            manifestVersion.set(manifest.getVersion());
            if (manifest.getServices() != null) {
                cachedManifest = manifest.getServices();
            }
        }
    }

    private void reportInBatches(List<ServiceCollectItem> items) {
        int batchSize = configService.getInt("service.collect.batch-size", 100);
        for (int i = 0; i < items.size(); i += batchSize) {
            List<ServiceCollectItem> batch = items.subList(i, Math.min(i + batchSize, items.size()));
            try {
                apiClient.reportStatus(batch);
            } catch (Exception e) {
                log.warn("状态上报失败 batch={} err={}", i / batchSize, e.getMessage());
            }
        }
    }
}
