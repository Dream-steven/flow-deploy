package com.demo.cicd.api.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import com.demo.cicd.dao.mapper.ServiceStatusSnapshotMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 对账任务：比对台账 current_status 与最新快照 status，不一致以快照为准回写。
 * 兜住 Worker 上报成功但更新失败、并发覆盖、人工改库等异常路径。
 */
@Component
public class ServiceReconcileJob {

    private final ServiceInstanceMapper instanceMapper;
    private final ServiceStatusSnapshotMapper snapshotMapper;

    public ServiceReconcileJob(ServiceInstanceMapper instanceMapper,
                               ServiceStatusSnapshotMapper snapshotMapper) {
        this.instanceMapper = instanceMapper;
        this.snapshotMapper = snapshotMapper;
    }

    @Scheduled(fixedDelay = 3600_000)
    public void reconcile() {
        List<ServiceInstance> all = instanceMapper.selectList(
                Wrappers.<ServiceInstance>lambdaQuery().eq(ServiceInstance::getEnabled, 1));
        for (ServiceInstance svc : all) {
            ServiceStatusSnapshot latest = snapshotMapper.selectOne(
                    Wrappers.<ServiceStatusSnapshot>lambdaQuery()
                            .eq(ServiceStatusSnapshot::getServiceId, svc.getId())
                            .orderByDesc(ServiceStatusSnapshot::getCollectedAt)
                            .last("LIMIT 1"));
            if (latest != null && !latest.getStatus().equals(svc.getCurrentStatus())) {
                svc.setCurrentStatus(latest.getStatus());
                svc.setLastChangeTime(TimeUtils.now());
                instanceMapper.updateById(svc);
            }
        }
    }
}
