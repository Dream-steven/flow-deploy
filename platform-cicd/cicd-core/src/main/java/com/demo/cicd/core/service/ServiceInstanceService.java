package com.demo.cicd.core.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 服务台账：手工登记/修改/停用、service_code 规范化、upsert 幂等、冲突校验、health_url 安全校验。
 */
@Service
public class ServiceInstanceService {

    private static final Logger log = LoggerFactory.getLogger(ServiceInstanceService.class);

    private static final Pattern NON_CODE = Pattern.compile("[^a-z0-9-]");

    private final ServiceInstanceMapper mapper;
    private final ConfigService configService;

    public ServiceInstanceService(ServiceInstanceMapper mapper, ConfigService configService) {
        this.mapper = mapper;
        this.configService = configService;
    }

    // ==================== 查询 ====================

    public PageResult<ServiceInstance> list(PageQuery q, String envCode, List<Integer> statuses, String keyword,
                                            Integer enabled) {
        var wrapper = Wrappers.<ServiceInstance>lambdaQuery()
                .eq(envCode != null && !envCode.isBlank(), ServiceInstance::getEnvCode, envCode)
                .in(statuses != null && !statuses.isEmpty(), ServiceInstance::getCurrentStatus, statuses)
                .eq(enabled != null, ServiceInstance::getEnabled, enabled)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(ServiceInstance::getServiceCode, keyword)
                        .or()
                        .like(ServiceInstance::getServiceName, keyword));
        Page<ServiceInstance> page = mapper.selectPage(
                new Page<>(q.getPage(), q.getSize()),
                wrapper.orderByDesc(ServiceInstance::getLastReportTime).orderByAsc(ServiceInstance::getServiceCode));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    public ServiceInstance get(Long id) {
        ServiceInstance s = mapper.selectById(id);
        if (s == null) {
            throw new BizException(ErrorCode.SVC_9001);
        }
        return s;
    }

    /** 按环境+编码查，不抛异常（自动登记/冲突判断用）。 */
    public ServiceInstance findByEnvAndCode(String envCode, String serviceCode) {
        return mapper.selectOne(Wrappers.<ServiceInstance>lambdaQuery()
                .eq(ServiceInstance::getEnvCode, envCode)
                .eq(ServiceInstance::getServiceCode, serviceCode));
    }

    // ==================== 手工登记 / 修改 / 停用 ====================

    @Transactional
    public ServiceInstance create(ServiceInstance req, Long operatorId) {
        String code = normalizeServiceCode(req.getServiceCode() != null && !req.getServiceCode().isBlank()
                ? req.getServiceCode()
                : req.getServiceName());
        req.setServiceCode(code);
        validateHealthUrl(req.getHealthUrl(), req.getTargetHost());

        ServiceInstance existing = findByEnvAndCode(req.getEnvCode(), code);
        if (existing != null) {
            throw new BizException(ErrorCode.SVC_9003);
        }
        req.setId(null);
        req.setCurrentStatus(0);
        req.setEnabled(req.getEnabled() == null ? 1 : req.getEnabled());
        req.setCreateBy(operatorId == null ? 0 : operatorId);
        req.setUpdateBy(operatorId == null ? 0 : operatorId);
        mapper.insert(req);
        return req;
    }

    @Transactional
    public ServiceInstance update(Long id, ServiceInstance req, Long operatorId) {
        ServiceInstance cur = get(id);
        if (req.getServiceName() != null) {
            cur.setServiceName(req.getServiceName());
        }
        if (req.getTargetHost() != null) {
            cur.setTargetHost(req.getTargetHost());
        }
        if (req.getTargetRef() != null) {
            cur.setTargetRef(req.getTargetRef());
        }
        if (req.getContainerName() != null) {
            cur.setContainerName(req.getContainerName());
        }
        if (req.getHealthUrl() != null) {
            validateHealthUrl(req.getHealthUrl(), cur.getTargetHost());
            cur.setHealthUrl(req.getHealthUrl());
        }
        if (req.getWorkerTag() != null) {
            cur.setWorkerTag(req.getWorkerTag());
        }
        if (req.getDeployType() != null) {
            cur.setDeployType(req.getDeployType());
        }
        if (req.getOwner() != null) {
            cur.setOwner(req.getOwner());
        }
        if (req.getNotifyConfig() != null) {
            cur.setNotifyConfig(req.getNotifyConfig());
        }
        if (req.getProjectName() != null) {
            cur.setProjectName(req.getProjectName());
        }
        if (req.getRemark() != null) {
            cur.setRemark(req.getRemark());
        }
        cur.setUpdateBy(operatorId);
        mapper.updateById(cur);
        return cur;
    }

    /** 停用：只置 enabled=0，不物理删除。 */
    @Transactional
    public void disable(Long id, Long operatorId) {
        ServiceInstance cur = get(id);
        cur.setEnabled(0);
        cur.setUpdateBy(operatorId);
        mapper.updateById(cur);
    }

    // ==================== 自动登记（upsert） ====================

    /**
     * 部署成功后自动登记：命中唯一键（env_code, service_code）时只更新运行信息，
     * 不覆盖 owner/remark/enabled/notify_config 等人为配置。
     */
    @Transactional
    public ServiceInstance upsert(ServiceInstance incoming, Long createBy) {
        String code = normalizeServiceCode(incoming.getServiceCode());
        incoming.setServiceCode(code);

        ServiceInstance existing = findByEnvAndCode(incoming.getEnvCode(), code);
        if (existing == null) {
            incoming.setId(null);
            incoming.setCurrentStatus(0);
            incoming.setEnabled(1);
            incoming.setCreateBy(createBy == null ? 0 : createBy);
            incoming.setUpdateBy(createBy == null ? 0 : createBy);
            mapper.insert(incoming);
            return incoming;
        }
        // 同环境同编码指向不同容器 → 冲突，要求人工确认归属
        if (existing.getTargetRef() != null && incoming.getTargetRef() != null
                && !existing.getTargetRef().equals(incoming.getTargetRef())) {
            throw new BizException(ErrorCode.SVC_9003);
        }
        // 只更新运行信息五个字段
        existing.setTargetRef(incoming.getTargetRef());
        existing.setContainerName(incoming.getContainerName());
        existing.setHealthUrl(incoming.getHealthUrl());
        existing.setCurrentImage(incoming.getCurrentImage());
        existing.setLastChangeTime(TimeUtils.now());
        if (incoming.getWorkerTag() != null) {
            existing.setWorkerTag(incoming.getWorkerTag());
        }
        if (incoming.getPipelineId() != null) {
            existing.setPipelineId(incoming.getPipelineId());
        }
        mapper.updateById(existing);
        return existing;
    }

    /**
     * 自动登记入口：从部署成功的执行记录 + DEPLOY 阶段参数推导服务台账并 upsert。
     * 只有显式配置了 ssh.host 的部署才登记，避免产生 target_host 为空（NOT NULL）的脏数据。
     */
    @Transactional
    public ServiceInstance upsertFromExecution(PipelineExecution exe, Map<String, Object> deployParams) {
        Map<String, Object> ssh = rawMap(deployParams.get("ssh"));
        Map<String, Object> hc = rawMap(deployParams.get("healthCheck"));
        String host = str(ssh, "host");
        if (host == null || host.isBlank()) {
            log.warn("跳过自动登记：DEPLOY params 缺少 ssh.host executionId={}", exe.getId());
            return null;
        }
        String containerName = str(ssh, "containerName", exe.getPipelineKey());
        String serviceCode = str(ssh, "serviceCode", containerName);

        String healthUrl = null;
        if ("HTTP".equalsIgnoreCase(str(hc, "type", "DOCKER"))) {
            // 端口取值链：healthCheck.port（schema 标准字段）> healthCheck.hostPort > ssh.hostPort
            // host 网络下 ssh.hostPort 与实际监听端口无关，只有 bridge 映射时才与容器端口一致
            int hostPort = intVal(hc, "port", intVal(hc, "hostPort", intVal(ssh, "hostPort", 8081)));
            String path = str(hc, "path", "/actuator/health");
            healthUrl = "http://" + host + (hostPort == 80 ? "" : ":" + hostPort) + path;
        }

        ServiceInstance s = new ServiceInstance();
        s.setServiceCode(serviceCode);
        s.setServiceName(exe.getPipelineKey());
        s.setEnvCode(exe.getEnvCode());
        s.setDeployType(2);
        s.setTargetHost(host);
        s.setTargetRef(containerName);
        s.setContainerName(containerName);
        s.setHealthUrl(healthUrl);
        s.setCurrentImage(exe.getImage());
        // workerTag 必须与实际采集的 worker 一致，否则清单按 tag 过滤时该服务永远不会被采集
        s.setWorkerTag(str(ssh, "workerTag",
                configService.getString("service.collect.worker-tag", "docker-worker-1")));
        s.setPipelineId(exe.getPipelineId());
        return upsert(s, exe.getTriggeredBy());
    }

    // ==================== 规范化与校验 ====================

    /**
     * service_code 规范化：转小写、[^a-z0-9-] 替换为连字符、合并连续连字符、去首尾连字符、截断 64。
     * 结果为空返回 SERVICE_CODE_INVALID。
     */
    public String normalizeServiceCode(String raw) {
        if (raw == null) {
            raw = "";
        }
        String code = raw.toLowerCase();
        code = NON_CODE.matcher(code).replaceAll("-");
        code = code.replaceAll("-{2,}", "-");
        code = code.replaceAll("^-+", "").replaceAll("-+$", "");
        if (code.length() > 64) {
            code = code.substring(0, 64);
        }
        if (code.isBlank()) {
            throw new BizException(ErrorCode.SVC_9002);
        }
        return code;
    }

    /**
     * health_url 安全校验：仅 http/https，禁回环、link-local、组播与云元数据地址 169.254.169.254。
     * 默认要求解析后 IP 与 target_host 解析后一致；不一致需白名单显式放行（本阶段白名单从配置读，默认空）。
     */
    public void validateHealthUrl(String url, String targetHost) {
        if (url == null || url.isBlank()) {
            return;
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (Exception e) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        InetAddress addr;
        try {
            addr = InetAddress.getByName(host);
        } catch (Exception e) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        if (addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isMulticastAddress()) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        byte[] ip = addr.getAddress();
        // 云元数据地址 169.254.169.254
        if (ip.length == 4 && (ip[0] & 0xff) == 169 && (ip[1] & 0xff) == 254
                && (ip[2] & 0xff) == 169 && (ip[3] & 0xff) == 254) {
            throw new BizException(ErrorCode.SVC_9006);
        }
        // 与 target_host 同源校验（目标主机可能是域名或 IP）
        if (targetHost != null && !targetHost.isBlank()) {
            try {
                InetAddress target = InetAddress.getByName(targetHost);
                if (!target.equals(addr)) {
                    // 跨网段需白名单，本阶段默认拒绝
                    throw new BizException(ErrorCode.SVC_9006);
                }
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(ErrorCode.SVC_9006);
            }
        }
    }

    // ==================== 参数解析辅助 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> rawMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : Map.of();
    }

    private String str(Map<String, Object> m, String key) {
        Object o = m.get(key);
        return o == null ? null : String.valueOf(o);
    }

    private String str(Map<String, Object> m, String key, String def) {
        String v = str(m, key);
        return v == null || v.isBlank() ? def : v;
    }

    private int intVal(Map<String, Object> m, String key, int def) {
        Object o = m.get(key);
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }
}
