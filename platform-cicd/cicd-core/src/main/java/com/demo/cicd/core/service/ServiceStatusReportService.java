package com.demo.cicd.core.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.dto.ServiceCollectItem;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import com.demo.cicd.dao.mapper.ServiceStatusSnapshotMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 状态批量上报落库：写快照（状态变化必写、未变按窗口去重）+ 更新台账当前状态。
 */
@Service
public class ServiceStatusReportService {

    private final ServiceInstanceMapper instanceMapper;
    private final ServiceStatusSnapshotMapper snapshotMapper;

    public ServiceStatusReportService(ServiceInstanceMapper instanceMapper,
                                      ServiceStatusSnapshotMapper snapshotMapper) {
        this.instanceMapper = instanceMapper;
        this.snapshotMapper = snapshotMapper;
    }

    @Transactional
    public void report(List<ServiceCollectItem> items, String workerId) {
        if (items == null || items.isEmpty()) {
            return;
        }
        LocalDateTime now = TimeUtils.now();
        for (ServiceCollectItem item : items) {
            if (item.getServiceId() == null) {
                continue;
            }
            ServiceInstance svc = instanceMapper.selectById(item.getServiceId());
            if (svc == null || svc.getEnabled() == null || svc.getEnabled() != 1) {
                continue;
            }
            if (shouldWriteSnapshot(svc, item, now)) {
                ServiceStatusSnapshot snap = new ServiceStatusSnapshot();
                snap.setServiceId(svc.getId());
                snap.setEnvCode(svc.getEnvCode());
                snap.setCollectedAt(item.getCollectedAt() != null ? item.getCollectedAt() : now);
                snap.setStatus(item.getStatus());
                snap.setImage(item.getImage());
                snap.setRestartCount(item.getRestartCount());
                snap.setStartedAt(item.getStartedAt());
                snap.setHealthCode(item.getHealthCode());
                snap.setHealthLatencyMs(item.getHealthLatencyMs());
                snap.setCpuPercent(item.getCpuPercent());
                snap.setMemUsedMb(item.getMemUsedMb());
                snap.setDetail(item.getDetail());
                snap.setCollector(workerId);
                snapshotMapper.insert(snap);
            }
            boolean statusChanged = svc.getCurrentStatus() == null
                    || !svc.getCurrentStatus().equals(item.getStatus());
            boolean imageChanged = item.getImage() != null && !item.getImage().isBlank()
                    && !item.getImage().equals(svc.getCurrentImage());
            if (statusChanged) {
                svc.setCurrentStatus(item.getStatus());
                svc.setLastChangeTime(now);
            }
            if (imageChanged) {
                svc.setCurrentImage(item.getImage());
            }
            svc.setLastReportTime(now);
            instanceMapper.updateById(svc);
        }
    }

    /** 快照写入：状态变化无条件写；状态未变按窗口去重（24h 内 1 分钟、超过 24h 5 分钟）。 */
    private boolean shouldWriteSnapshot(ServiceInstance svc, ServiceCollectItem item, LocalDateTime now) {
        ServiceStatusSnapshot last = snapshotMapper.selectOne(Wrappers.<ServiceStatusSnapshot>lambdaQuery()
                .eq(ServiceStatusSnapshot::getServiceId, svc.getId())
                .orderByDesc(ServiceStatusSnapshot::getId)
                .last("LIMIT 1"));
        if (last == null) {
            return true;
        }
        if (!last.getStatus().equals(item.getStatus())) {
            return true;
        }
        LocalDateTime lastAt = last.getCollectedAt();
        if (lastAt == null) {
            return true;
        }
        long diffSec = Duration.between(lastAt, now).getSeconds();
        long windowSec = lastAt.isBefore(now.minusDays(1)) ? 300 : 60;
        return diffSec >= windowSec;
    }
}
