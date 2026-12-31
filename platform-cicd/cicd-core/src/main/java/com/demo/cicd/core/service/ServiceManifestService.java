package com.demo.cicd.core.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.dto.ServiceManifest;
import com.demo.cicd.common.dto.ServiceManifestItem;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.util.List;

/**
 * 清单拉取：按 workerTag 返回启用中的服务清单与版本号，供 Worker 增量比对。
 */
@Service
public class ServiceManifestService {

    private final ServiceInstanceMapper instanceMapper;

    public ServiceManifestService(ServiceInstanceMapper instanceMapper) {
        this.instanceMapper = instanceMapper;
    }

    public ServiceManifest manifest(String workerTag, long version) {
        long current = currentVersion(workerTag);
        if (current == version) {
            return new ServiceManifest(current, List.of());
        }
        List<ServiceInstance> list = instanceMapper.selectList(Wrappers.<ServiceInstance>lambdaQuery()
                .and(w -> w.eq(ServiceInstance::getWorkerTag, workerTag)
                        .or()
                        // 兼容历史数据：未指定 worker 的服务（worker_tag=default）由任意 worker 采集
                        .eq(ServiceInstance::getWorkerTag, "default"))
                .eq(ServiceInstance::getEnabled, 1)
                .orderByAsc(ServiceInstance::getId));
        List<ServiceManifestItem> items = list.stream().map(this::toItem).toList();
        return new ServiceManifest(current, items);
    }

    private long currentVersion(String workerTag) {
        ServiceInstance latest = instanceMapper.selectOne(Wrappers.<ServiceInstance>lambdaQuery()
                .and(w -> w.eq(ServiceInstance::getWorkerTag, workerTag)
                        .or()
                        .eq(ServiceInstance::getWorkerTag, "default"))
                .orderByDesc(ServiceInstance::getUpdateTime)
                .last("LIMIT 1"));
        if (latest == null || latest.getUpdateTime() == null) {
            return 0;
        }
        return latest.getUpdateTime().atZone(ZoneId.systemDefault()).toEpochSecond();
    }

    private ServiceManifestItem toItem(ServiceInstance s) {
        ServiceManifestItem item = new ServiceManifestItem();
        item.setId(s.getId());
        item.setServiceCode(s.getServiceCode());
        item.setServiceName(s.getServiceName());
        item.setEnvCode(s.getEnvCode());
        item.setDeployType(s.getDeployType());
        item.setTargetHost(s.getTargetHost());
        item.setTargetRef(s.getTargetRef());
        item.setContainerName(s.getContainerName());
        item.setHealthUrl(s.getHealthUrl());
        item.setWorkerTag(s.getWorkerTag());
        item.setEnabled(s.getEnabled());
        return item;
    }
}
