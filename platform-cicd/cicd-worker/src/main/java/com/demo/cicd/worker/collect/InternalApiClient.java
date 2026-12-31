package com.demo.cicd.worker.collect;

import com.demo.cicd.common.dto.ServiceCollectItem;
import com.demo.cicd.common.dto.ServiceManifest;
import com.demo.cicd.common.util.HmacUtils;
import com.demo.cicd.common.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Worker 访问管控内部接口的客户端：清单拉取、状态批量上报（HMAC 签名）。
 */
@Component
public class InternalApiClient {

    private static final Logger log = LoggerFactory.getLogger(InternalApiClient.class);

    private final String apiBaseUrl;
    private final String workerId;
    private final String secret;
    private final HttpClient httpClient;

    public InternalApiClient(
            @Value("${cicd.worker.api-base-url:http://127.0.0.1:8080}") String apiBaseUrl,
            @Value("${cicd.worker.id:worker-1}") String workerId,
            @Value("${cicd.service.hmac.secret:}") String secret) {
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
        this.workerId = workerId;
        this.secret = secret;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    /** 拉取清单；version 用于增量比对。 */
    public ServiceManifest fetchManifest(String workerTag, long version) {
        String url = apiBaseUrl + "/internal/service/instances?workerTag="
                + URLEncoder.encode(workerTag, StandardCharsets.UTF_8) + "&version=" + version;
        String body = send(url, "GET", "");
        if (body == null || body.isBlank()) {
            return new ServiceManifest(version, List.of());
        }
        return JsonUtils.fromJson(body, ServiceManifest.class);
    }

    /** 批量上报状态，单批最多 100 条（由调用方分片）。 */
    public boolean reportStatus(List<ServiceCollectItem> items) {
        if (items == null || items.isEmpty()) {
            return true;
        }
        String body = JsonUtils.toJson(items);
        String resp = send(apiBaseUrl + "/internal/service/status", "POST", body);
        return resp != null;
    }

    /** 回传操作执行结果。 */
    public boolean reportOpsResult(Object result) {
        String body = JsonUtils.toJson(result);
        String resp = send(apiBaseUrl + "/internal/service/ops/result", "POST", body);
        return resp != null;
    }

    private String send(String url, String method, String body) {
        long ts = System.currentTimeMillis() / 1000;
        String bodySha = HmacUtils.sha256Hex(body);
        String sig = HmacUtils.sign(secret, workerId, ts, bodySha);
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-Worker-Id", workerId)
                    .header("X-Timestamp", String.valueOf(ts))
                    .header("X-Signature", sig);
            if ("GET".equals(method)) {
                b.GET();
            } else {
                b.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            }
            HttpResponse<String> resp = httpClient.send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return resp.body();
            }
            log.warn("内部接口返回非 2xx url={} status={} body={}", url, resp.statusCode(), resp.body());
            return null;
        } catch (Exception e) {
            log.warn("内部接口调用失败 url={} err={}", url, e.getMessage());
            return null;
        }
    }
}
