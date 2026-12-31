package com.demo.cicd.core.definition;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.constant.RoleCode;
import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.core.definition.model.PipelineVariable;
import com.demo.cicd.core.definition.model.StageDefinition;
import com.demo.cicd.core.definition.model.TriggerConfig;
import com.demo.cicd.dao.entity.PipelineDefinition;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineDefinitionMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 流水线定义 CRUD + 启停 + 逻辑删除。
 */
@Service
public class PipelineService {

    private static final Pattern KEY = Pattern.compile("^[a-z][a-z0-9-]{2,63}$");
    private static final Set<String> ACTIVE = Set.of("PENDING", "QUEUED", "RUNNING", "WAITING_APPROVAL");

    private final PipelineDefinitionMapper pipelineMapper;
    private final PipelineExecutionMapper executionMapper;
    private final StageConfigValidator stageConfigValidator;
    private final VariableResolver variableResolver;

    public PipelineService(PipelineDefinitionMapper pipelineMapper,
                           PipelineExecutionMapper executionMapper,
                           StageConfigValidator stageConfigValidator,
                           VariableResolver variableResolver) {
        this.pipelineMapper = pipelineMapper;
        this.executionMapper = executionMapper;
        this.stageConfigValidator = stageConfigValidator;
        this.variableResolver = variableResolver;
    }

    public PageResult<PipelineDefinition> list(PageQuery q, String keyword, Integer status,
                                               Long ownerId, String roleCode, Long currentUserId) {
        var wrapper = Wrappers.<PipelineDefinition>lambdaQuery()
                .eq(PipelineDefinition::getDeleted, 0)
                .like(keyword != null && !keyword.isBlank(), PipelineDefinition::getName, keyword)
                .eq(status != null, PipelineDefinition::getStatus, status);
        applyDataScope(wrapper, roleCode, currentUserId, ownerId);
        Page<PipelineDefinition> page = pipelineMapper.selectPage(
                new Page<>(q.getPage(), q.getSize()), wrapper.orderByDesc(PipelineDefinition::getCreateTime));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    public PipelineDefinition get(Long id, String roleCode, Long currentUserId) {
        PipelineDefinition def = requireById(id);
        checkDataScope(def, roleCode, currentUserId);
        return def;
    }

    @Transactional
    public PipelineDefinition create(PipelineDefinition def, Long operatorId) {
        validateKey(def.getPipelineKey());
        validateRepoUrl(def.getRepoUrl());
        Map stageConfig = parseStageConfig(def.getStageConfig());
        stageConfigValidator.validate(stageConfig);
        variableResolver.validatePipelineVars(parsePipelineVars(def.getPipelineVars()));

        Long count = pipelineMapper.selectCount(Wrappers.<PipelineDefinition>lambdaQuery()
                .eq(PipelineDefinition::getPipelineKey, def.getPipelineKey()));
        if (count > 0) {
            throw new BizException(ErrorCode.PIPE_2006);
        }
        def.setId(null);
        def.setOwnerId(def.getOwnerId() != null ? def.getOwnerId() : operatorId);
        def.setCreatedBy(operatorId);
        def.setStatus(def.getStatus() == null ? 1 : def.getStatus());
        def.setDeleted(0);
        pipelineMapper.insert(def);
        return def;
    }

    @Transactional
    public PipelineDefinition update(Long id, PipelineDefinition req, Long operatorId, String roleCode) {
        PipelineDefinition def = get(id, roleCode, operatorId);
        if (roleCode.equals(RoleCode.DEVELOPER.name()) && !def.getOwnerId().equals(operatorId)) {
            throw new BizException(ErrorCode.COMMON_1005);
        }
        validateRepoUrl(req.getRepoUrl());
        Map stageConfig = parseStageConfig(req.getStageConfig());
        stageConfigValidator.validate(stageConfig);
        variableResolver.validatePipelineVars(parsePipelineVars(req.getPipelineVars()));

        req.setId(id);
        req.setPipelineKey(def.getPipelineKey()); // pipeline_key 不可改
        req.setOwnerId(def.getOwnerId());
        req.setCreatedBy(def.getCreatedBy());
        req.setDeleted(0);
        pipelineMapper.updateById(req);
        return pipelineMapper.selectById(id);
    }

    @Transactional
    public void changeStatus(Long id, int status, Long operatorId, String roleCode) {
        PipelineDefinition def = get(id, roleCode, operatorId);
        if (status == 0) {
            Long active = executionMapper.selectCount(Wrappers.<PipelineExecution>lambdaQuery()
                    .eq(PipelineExecution::getPipelineId, id)
                    .in(PipelineExecution::getStatus, ACTIVE));
            if (active > 0) {
                throw new BizException(ErrorCode.PIPE_2009);
            }
        }
        def.setStatus(status);
        pipelineMapper.updateById(def);
    }

    @Transactional
    public void delete(Long id, Long operatorId) {
        PipelineDefinition def = requireById(id);
        Long active = executionMapper.selectCount(Wrappers.<PipelineExecution>lambdaQuery()
                .eq(PipelineExecution::getPipelineId, id)
                .in(PipelineExecution::getStatus, ACTIVE));
        if (active > 0) {
            throw new BizException(ErrorCode.PIPE_2009);
        }
        def.setDeleted(1);
        pipelineMapper.updateById(def);
    }

    // ---------- 校验 ----------

    private void validateKey(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new BizException(ErrorCode.PIPE_2002).context("field", "pipelineKey");
        }
    }

    private void validateRepoUrl(String url) {
        if (url == null || !(url.startsWith("ssh://") || url.startsWith("git@") || url.startsWith("https://"))) {
            throw new BizException(ErrorCode.PIPE_2011);
        }
    }

    // ---------- 数据范围 ----------

    private void applyDataScope(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<PipelineDefinition> wrapper,
                                String roleCode, Long currentUserId, Long ownerId) {
        if (roleCode.equals(RoleCode.DEVELOPER.name())) {
            wrapper.eq(PipelineDefinition::getOwnerId, currentUserId);
        } else if (ownerId != null) {
            wrapper.eq(PipelineDefinition::getOwnerId, ownerId);
        }
    }

    private void checkDataScope(PipelineDefinition def, String roleCode, Long currentUserId) {
        if (roleCode.equals(RoleCode.DEVELOPER.name()) && !def.getOwnerId().equals(currentUserId)) {
            throw new BizException(ErrorCode.COMMON_1005);
        }
    }

    private PipelineDefinition requireById(Long id) {
        PipelineDefinition def = pipelineMapper.selectById(id);
        if (def == null || def.getDeleted() != null && def.getDeleted() == 1) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        return def;
    }

    // ---------- JSON 解析 ----------

    public static Map<String, StageDefinition> parseStageConfig(String json) {
        if (json == null || json.isBlank()) {
            throw new BizException(ErrorCode.PIPE_2001);
        }
        return JsonUtils.fromJson(json, new TypeReference<LinkedHashMap<String, StageDefinition>>() {
        });
    }

    public static List<PipelineVariable> parsePipelineVars(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return JsonUtils.fromJson(json, new TypeReference<List<PipelineVariable>>() {
        });
    }

    public static TriggerConfig parseTriggerConfig(String json) {
        if (json == null || json.isBlank()) {
            return new TriggerConfig();
        }
        return JsonUtils.fromJson(json, TriggerConfig.class);
    }
}
