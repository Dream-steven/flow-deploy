package com.demo.cicd.core.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.dao.entity.SysConfig;
import com.demo.cicd.dao.mapper.SysConfigMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 平台配置：带类型与范围的读写。
 */
@Service
public class ConfigService {

    private final SysConfigMapper configMapper;

    public ConfigService(SysConfigMapper configMapper) {
        this.configMapper = configMapper;
    }

    public List<SysConfig> list(String keyword) {
        return configMapper.selectList(Wrappers.<SysConfig>lambdaQuery()
                .like(keyword != null && !keyword.isBlank(), SysConfig::getConfigKey, keyword)
                .orderByAsc(SysConfig::getConfigKey));
    }

    public SysConfig get(String key) {
        SysConfig cfg = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, key));
        if (cfg == null) {
            throw new BizException(ErrorCode.CFG_7101);
        }
        return cfg;
    }

    public String getString(String key, String def) {
        SysConfig cfg = find(key);
        return cfg == null ? def : cfg.getConfigValue();
    }

    public int getInt(String key, int def) {
        SysConfig cfg = find(key);
        if (cfg == null) {
            return def;
        }
        try {
            return Integer.parseInt(cfg.getConfigValue());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public boolean getBool(String key, boolean def) {
        SysConfig cfg = find(key);
        return cfg == null ? def : Boolean.parseBoolean(cfg.getConfigValue());
    }

    public int maxConcurrent() {
        return Math.max(1, getInt("execution.maxConcurrent", 3));
    }

    @Transactional
    public SysConfig update(String key, String value, Long operatorId) {
        SysConfig cfg = get(key);
        if (cfg.getEditable() == 0) {
            throw new BizException(ErrorCode.CFG_7103);
        }
        validateValue(cfg.getValueType(), value, key);
        cfg.setConfigValue(value);
        cfg.setUpdateBy(operatorId);
        configMapper.updateById(cfg);
        return cfg;
    }

    private void validateValue(String type, String value, String key) {
        switch (type) {
            case "INT" -> {
                try {
                    int v = Integer.parseInt(value);
                    if ("execution.maxConcurrent".equals(key) && v < 1) {
                        throw new BizException(ErrorCode.CFG_7102);
                    }
                } catch (NumberFormatException e) {
                    throw new BizException(ErrorCode.CFG_7102);
                }
            }
            case "BOOL" -> {
                if (!("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))) {
                    throw new BizException(ErrorCode.CFG_7102);
                }
            }
            case "JSON" -> {
                try {
                    JsonUtils.mapper().readTree(value);
                } catch (Exception e) {
                    throw new BizException(ErrorCode.CFG_7102);
                }
            }
            default -> {
            }
        }
    }

    private SysConfig find(String key) {
        return configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, key));
    }
}
