package com.demo.cicd.core.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.ServiceStatus;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import com.demo.cicd.dao.mapper.ServiceStatusSnapshotMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 状态历史查询：按时间范围聚合，区间内取严重性最高的状态码（不取最小状态码）。
 */
@Service
public class ServiceStatusHistoryService {

    private final ServiceStatusSnapshotMapper snapshotMapper;

    public ServiceStatusHistoryService(ServiceStatusSnapshotMapper snapshotMapper) {
        this.snapshotMapper = snapshotMapper;
    }

    public List<Map<String, Object>> history(Long serviceId, LocalDateTime from, LocalDateTime to, String interval) {
        LocalDateTime end = to == null ? LocalDateTime.now() : to;
        LocalDateTime start = from == null ? end.minusHours(6) : from;
        long bucketSec = resolveBucket(start, end, interval);

        List<ServiceStatusSnapshot> snaps = snapshotMapper.selectList(
                Wrappers.<ServiceStatusSnapshot>lambdaQuery()
                        .eq(ServiceStatusSnapshot::getServiceId, serviceId)
                        .ge(ServiceStatusSnapshot::getCollectedAt, start)
                        .le(ServiceStatusSnapshot::getCollectedAt, end)
                        .orderByAsc(ServiceStatusSnapshot::getCollectedAt));

        Map<Long, Integer> bucketStatus = new HashMap<>();
        Map<Long, Integer> bucketSeverity = new HashMap<>();
        Map<Long, LocalDateTime> bucketTime = new HashMap<>();
        for (ServiceStatusSnapshot snap : snaps) {
            long bucket = epochSecond(snap.getCollectedAt()) / bucketSec;
            int sev = ServiceStatus.of(snap.getStatus()).getSeverity();
            if (!bucketSeverity.containsKey(bucket) || sev > bucketSeverity.get(bucket)) {
                bucketSeverity.put(bucket, sev);
                bucketStatus.put(bucket, snap.getStatus());
                bucketTime.put(bucket, snap.getCollectedAt());
            }
        }
        List<Map<String, Object>> points = new ArrayList<>();
        bucketStatus.keySet().stream().sorted().forEach(bucket -> {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("time", bucketTime.get(bucket));
            p.put("status", bucketStatus.get(bucket));
            points.add(p);
        });
        return points;
    }

    private long resolveBucket(LocalDateTime from, LocalDateTime to, String interval) {
        if ("1m".equals(interval)) {
            return 60;
        }
        if ("5m".equals(interval)) {
            return 300;
        }
        // auto：六小时内按分钟，超过六小时按五分钟
        return java.time.Duration.between(from, to).toHours() > 6 ? 300 : 60;
    }

    private long epochSecond(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toEpochSecond();
    }
}
