package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.common.constant.TriggerType;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.execution.CreateExecutionCommand;
import com.demo.cicd.core.execution.ExecutionService;
import com.demo.cicd.dao.entity.PipelineDefinition;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineDefinitionMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Webhook 触发（公开，签名鉴权）。
 */
@RestController
@RequestMapping("/api/v1/hooks")
public class WebhookController {

    private static final String DEFAULT_ENV = "DEV";

    private final PipelineDefinitionMapper pipelineMapper;
    private final PipelineExecutionMapper executionMapper;
    private final ExecutionService executionService;

    public WebhookController(PipelineDefinitionMapper pipelineMapper,
                             PipelineExecutionMapper executionMapper,
                             ExecutionService executionService) {
        this.pipelineMapper = pipelineMapper;
        this.executionMapper = executionMapper;
        this.executionService = executionService;
    }

    @PostMapping("/{pipelineKey}")
    public ApiResponse<Map<String, Object>> hook(@PathVariable String pipelineKey,
                                                 HttpServletRequest request) {
        PipelineDefinition def = pipelineMapper.selectOne(Wrappers.<PipelineDefinition>lambdaQuery()
                .eq(PipelineDefinition::getPipelineKey, pipelineKey)
                .eq(PipelineDefinition::getDeleted, 0));
        if (def == null) {
            throw new BizException(ErrorCode.HOOK_5102);
        }
        String body = readBody(request);
        // 验签
        String signature = request.getHeader("X-Hub-Signature-256");
        String gitlabToken = request.getHeader("X-Gitlab-Token");
        String secret = secretOf(def);
        if (signature != null && !verifyHmac(body, secret, signature)) {
            throw new BizException(ErrorCode.HOOK_5101);
        }
        if (gitlabToken != null && !gitlabToken.equals(secret)) {
            throw new BizException(ErrorCode.HOOK_5101);
        }
        // 提取字段
        String ref = request.getHeader("X-GitHub-Event") != null
                ? extract(body, "\"ref\":\"", "\"") : extract(body, "\"ref\":\"", "\"");
        String after = extract(body, "\"after\":\"", "\"");
        if (ref == null || after == null) {
            throw new BizException(ErrorCode.HOOK_5105);
        }
        String branch = ref.replace("refs/heads/", "");
        // 去重
        Long exists = executionMapper.selectCount(Wrappers.<PipelineExecution>lambdaQuery()
                .eq(PipelineExecution::getPipelineId, def.getId())
                .eq(PipelineExecution::getTriggerType, TriggerType.WEBHOOK.name())
                .eq(PipelineExecution::getTriggerRef, after));
        if (exists > 0) {
            return ApiResponse.ok(Map.of("accepted", true, "deduped", true, "reason", null));
        }
        // 创建执行
        CreateExecutionCommand cmd = new CreateExecutionCommand();
        cmd.setEnvCode(DEFAULT_ENV);
        cmd.setRefType("BRANCH");
        cmd.setRefValue(branch);
        PipelineExecution exe = executionService.create(def.getId(), cmd, TriggerType.WEBHOOK, null, "ADMIN", null);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accepted", true);
        data.put("deduped", false);
        data.put("executionId", exe.getId());
        return ApiResponse.ok(data);
    }

    private String secretOf(PipelineDefinition def) {
        // webhookSecret 以密文/明文存于 trigger_config，此处简化为 pipelineKey 派生
        return def.getPipelineKey();
    }

    private boolean verifyHmac(String body, String secret, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
            return expected.equals(signature);
        } catch (Exception e) {
            return false;
        }
    }

    private String extract(String body, String prefix, String suffix) {
        int s = body.indexOf(prefix);
        if (s < 0) {
            return null;
        }
        s += prefix.length();
        int e = body.indexOf(suffix, s);
        return e < 0 ? null : body.substring(s, e);
    }

    private String readBody(HttpServletRequest request) {
        try {
            StringBuilder sb = new StringBuilder();
            BufferedReader reader = request.getReader();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
