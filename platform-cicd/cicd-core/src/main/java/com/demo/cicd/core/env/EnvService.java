package com.demo.cicd.core.env;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.dao.entity.PipelineEnv;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineEnvMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * 环境字典与 is_production 唯一性校验。
 */
@Service
public class EnvService {

    private static final Set<String> ACTIVE = Set.of("PENDING", "QUEUED", "RUNNING", "WAITING_APPROVAL");

    private final PipelineEnvMapper envMapper;
    private final PipelineExecutionMapper executionMapper;

    public EnvService(PipelineEnvMapper envMapper, PipelineExecutionMapper executionMapper) {
        this.envMapper = envMapper;
        this.executionMapper = executionMapper;
    }

    public List<PipelineEnv> list(Boolean enabled) {
        return envMapper.selectList(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(enabled != null, PipelineEnv::getEnabled, enabled != null && enabled ? 1 : 0)
                .orderByAsc(PipelineEnv::getSortNo));
    }

    public PipelineEnv getByCode(String envCode) {
        PipelineEnv env = envMapper.selectOne(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(PipelineEnv::getEnvCode, envCode));
        if (env == null) {
            throw new BizException(ErrorCode.ENV_6101);
        }
        return env;
    }

    @Transactional
    public PipelineEnv update(String envCode, PipelineEnv req) {
        PipelineEnv env = getByCode(envCode);
        if (req.getEnvCode() != null && !envCode.equals(req.getEnvCode())) {
            throw new BizException(ErrorCode.ENV_6104);
        }
        if (req.getIsProduction() != null && req.getIsProduction() == 1 && env.getIsProduction() != 1) {
            Long prod = envMapper.selectCount(Wrappers.<PipelineEnv>lambdaQuery()
                    .eq(PipelineEnv::getIsProduction, 1));
            if (prod > 0) {
                throw new BizException(ErrorCode.ENV_6102);
            }
        }
        if (req.getEnabled() != null && req.getEnabled() == 0) {
            Long active = executionMapper.selectCount(Wrappers.<PipelineExecution>lambdaQuery()
                    .eq(PipelineExecution::getEnvCode, envCode)
                    .in(PipelineExecution::getStatus, ACTIVE));
            if (active > 0) {
                throw new BizException(ErrorCode.ENV_6103);
            }
        }
        req.setId(env.getId());
        req.setEnvCode(envCode);
        envMapper.updateById(req);
        return envMapper.selectById(env.getId());
    }
}
