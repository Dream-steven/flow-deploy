package com.demo.cicd.api.controller;

import com.demo.cicd.api.security.HmacValidator;
import com.demo.cicd.api.security.InternalRateLimiter;
import com.demo.cicd.common.dto.ServiceCollectItem;
import com.demo.cicd.common.dto.ServiceManifest;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.core.service.ServiceManifestService;
import com.demo.cicd.core.service.ServiceOperationService;
import com.demo.cicd.core.service.ServiceStatusReportService;
import com.demo.cicd.core.queue.payload.OpsResultMessage;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 服务运行视图内部接口（Worker 调用，HMAC 鉴权）。
 */
@RestController
@RequestMapping("/internal/service")
public class InternalServiceController {

    private final HmacValidator hmacValidator;
    private final InternalRateLimiter rateLimiter;
    private final ServiceManifestService manifestService;
    private final ServiceStatusReportService reportService;
    private final ServiceOperationService operationService;

    public InternalServiceController(HmacValidator hmacValidator,
                                     InternalRateLimiter rateLimiter,
                                     ServiceManifestService manifestService,
                                     ServiceStatusReportService reportService,
                                     ServiceOperationService operationService) {
        this.hmacValidator = hmacValidator;
        this.rateLimiter = rateLimiter;
        this.manifestService = manifestService;
        this.reportService = reportService;
        this.operationService = operationService;
    }

    @GetMapping("/instances")
    public ServiceManifest instances(@RequestParam String workerTag,
                                     @RequestParam(defaultValue = "0") long version,
                                     HttpServletRequest req) {
        verify(req, "");
        return manifestService.manifest(workerTag, version);
    }

    @PostMapping("/status")
    public void status(@RequestBody String body, HttpServletRequest req) {
        verify(req, body);
        if (!rateLimiter.tryAcquire(workerId(req))) {
            throw new BizException(ErrorCode.SVC_9019);
        }
        List<ServiceCollectItem> items = JsonUtils.fromJson(body, new TypeReference<List<ServiceCollectItem>>() {
        });
        reportService.report(items, workerId(req));
    }

    @PostMapping("/ops/result")
    public void opsResult(@RequestBody String body, HttpServletRequest req) {
        verify(req, body);
        OpsResultMessage result = JsonUtils.fromJson(body, OpsResultMessage.class);
        operationService.updateResult(result.getRequestId(), result.getResult(),
                result.getMessage(), result.getFinishTime());
    }

    private void verify(HttpServletRequest req, String body) {
        if (!hmacValidator.validate(workerId(req), req.getHeader("X-Timestamp"),
                req.getHeader("X-Signature"), body)) {
            throw new BizException(ErrorCode.COMMON_1003);
        }
    }

    private String workerId(HttpServletRequest req) {
        return req.getHeader("X-Worker-Id");
    }
}
