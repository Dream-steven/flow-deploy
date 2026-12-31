package com.demo.cicd.api.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.ServiceStatus;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import com.demo.cicd.dao.mapper.ServiceStatusSnapshotMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 失联巡检：last_report_time 超阈值且 enabled=1 的服务置未知（9）并写一条快照。
 * 已是 9 的只检查不重复写，避免离线服务灌满快照表。
 */
@Component
public class ServiceOfflineJob {

    private final ServiceInstanceMapper instanceMapper;
    private final ServiceStatusSnapshotMapper snapshotMapper;
    private final ConfigService configService;

    public ServiceOfflineJob(ServiceInstanceMapper instanceMapper,
                             ServiceStatusSnapshotMapper snapshotMapper,
                             ConfigService configService) {
        this.instanceMapper = instanceMapper;
        this.snapshotMapper = snapshotMapper;
        this.configService = configService;
    }

    @Scheduled(fixedDelay = 60_000)
    public void checkOffline() {
        int threshold = configService.getInt("service.status.offline-threshold", 90);
        LocalDateTime now = TimeUtils.now();
        LocalDateTime before = now.minusSeconds(threshold);
        List<ServiceInstance> offline = instanceMapper.selectList(Wrappers.<ServiceInstance>lambdaQuery()
                .eq(ServiceInstance::getEnabled, 1)
                .and(w -> w.lt(ServiceInstance::getLastReportTime, before)
                        .or(w2 -> w2.isNull(ServiceInstance::getLastReportTime)
                                .lt(ServiceInstance::getCreateTime, before))));
        for (ServiceInstance svc : offline) {
            if (svc.getCurrentStatus() != null && svc.getCurrentStatus() == ServiceStatus.UNKNOWN.getCode()) {
                continue; // 已是 9，不重复写
            }
            svc.setCurrentStatus(ServiceStatus.UNKNOWN.getCode());
            svc.setLastChangeTime(now);
            instanceMapper.updateById(svc);

            ServiceStatusSnapshot snap = new ServiceStatusSnapshot();
            snap.setServiceId(svc.getId());
            snap.setEnvCode(svc.getEnvCode());
            snap.setCollectedAt(now);
            snap.setStatus(ServiceStatus.UNKNOWN.getCode());
            snap.setRestartCount(0);
            snap.setDetail("未上报");
            snap.setCollector("offline-checker");
            snapshotMapper.insert(snap);
        }
    }
}
