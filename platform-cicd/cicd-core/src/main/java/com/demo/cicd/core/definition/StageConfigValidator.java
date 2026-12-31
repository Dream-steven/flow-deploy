package com.demo.cicd.core.definition;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.definition.model.StageDefinition;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 阶段配置校验：覆盖 PIPE_2001 / 2002 / 2003 / 2004 / 2005 / 2010。
 */
@Component
public class StageConfigValidator {

    private static final Pattern IMAGE_TAG = Pattern.compile("^[^/\\s]+(/[^/\\s]+)*:[A-Za-z0-9._-]+$");

    public void validate(Map<String, StageDefinition> config) {
        if (config == null || config.size() != StageCode.values().length) {
            throw new BizException(ErrorCode.PIPE_2001);
        }
        // 顺序：FETCH < REVIEW < PACKAGE < IMAGE_BUILD < IMAGE_PUSH < DEPLOY
        int expectedSeq = 1;
        for (StageCode code : StageCode.values()) {
            StageDefinition def = config.get(code.name());
            if (def == null) {
                throw new BizException(ErrorCode.PIPE_2001);
            }
            expectedSeq++;
        }
        // 关闭组合规则
        for (StageCode code : StageCode.values()) {
            StageDefinition def = config.get(code.name());
            validateTimeout(def);
            if (!def.isEnabled()) {
                if (code == StageCode.FETCH || code == StageCode.IMAGE_BUILD || code == StageCode.IMAGE_PUSH) {
                    continue;
                }
                // 前端等多阶段构建场景：构建在 IMAGE_BUILD 的 Dockerfile 内完成，PACKAGE 允许关闭
                if (code == StageCode.PACKAGE && config.get(StageCode.IMAGE_BUILD.name()).isEnabled()) {
                    continue;
                }
                throw new BizException(ErrorCode.PIPE_2010);
            }
        }
        // 逐阶段参数结构校验
        for (StageCode code : StageCode.values()) {
            validateParams(code, config.get(code.name()));
        }
        // 镜像回退规则
        boolean buildOff = !config.get(StageCode.IMAGE_BUILD.name()).isEnabled();
        boolean pushOff = !config.get(StageCode.IMAGE_PUSH.name()).isEnabled();
        if (buildOff || pushOff) {
            Object existingImage = config.get(StageCode.DEPLOY.name()).getParams().get("existingImage");
            if (existingImage == null || existingImage.toString().isBlank()
                    || !IMAGE_TAG.matcher(existingImage.toString()).matches()) {
                throw new BizException(ErrorCode.PIPE_2003);
            }
        }
        // 代码拉取回退规则
        StageDefinition fetch = config.get(StageCode.FETCH.name());
        if (!fetch.isEnabled()) {
            Object fixedVersion = fetch.getParams().get("fixedVersion");
            if (fixedVersion == null || fixedVersion.toString().isBlank()) {
                throw new BizException(ErrorCode.PIPE_2004);
            }
        }
    }

    private void validateTimeout(StageDefinition def) {
        if (def.getTimeoutMinutes() < 1 || def.getTimeoutMinutes() > 1440) {
            throw new BizException(ErrorCode.PIPE_2005);
        }
    }

    private void validateParams(StageCode code, StageDefinition def) {
        if (!def.isEnabled()) {
            return;
        }
        Map<String, Object> p = def.getParams();
        switch (code) {
            case FETCH -> require(p, "refType", "credentialRef");
            case REVIEW -> require(p, "tool", "projectKey");
            case PACKAGE -> {
                require(p, "tool");
                Object goals = p.get("goals");
                if (!(goals instanceof List) || ((List<?>) goals).isEmpty()) {
                    throw new BizException(ErrorCode.PIPE_2002).context("field", "PACKAGE.params.goals");
                }
            }
            case IMAGE_BUILD -> require(p, "dockerfile", "contextDir", "imageRepo");
            case IMAGE_PUSH -> require(p, "credentialRef", "repository");
            case DEPLOY -> {
                require(p, "mode", "healthCheck");
                Object mode = p.get("mode");
                if ("K8S".equals(mode)) {
                    if (p.get("k8s") == null) {
                        throw new BizException(ErrorCode.PIPE_2002).context("field", "DEPLOY.params.k8s");
                    }
                } else if ("SSH".equals(mode)) {
                    if (p.get("ssh") == null) {
                        throw new BizException(ErrorCode.PIPE_2002).context("field", "DEPLOY.params.ssh");
                    }
                }
            }
            default -> {
            }
        }
    }

    private void require(Map<String, Object> p, String... fields) {
        for (String f : fields) {
            if (p.get(f) == null || p.get(f).toString().isBlank()) {
                throw new BizException(ErrorCode.PIPE_2002).context("field", f);
            }
        }
    }
}
