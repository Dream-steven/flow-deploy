package com.demo.cicd.worker.operator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * 镜像仓库算子：查询 tag/digest 存在性（回滚前置校验），走 Registry v2 HTTP API。
 * 匿名访问被拒时按 WWW-Authenticate 换取 Bearer token 重试。
 */
@Component
public class RegistryOperator {

    private static final Logger log = LoggerFactory.getLogger(RegistryOperator.class);

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public boolean tagExists(String image) {
        return manifestExists(image, "tag");
    }

    public boolean digestExists(String image, String digest) {
        return manifestExists(image, digest.startsWith("sha256:") ? digest : "sha256:" + digest);
    }

    private boolean manifestExists(String image, String reference) {
        RegistryRef ref = parse(image);
        if (ref == null || ref.host == null) {
            return false; // 无 host 的本地镜像名，交给 daemon exists 判断
        }
        String path = "/v2/" + ref.repository + "/manifests/" + reference;
        try {
            int status = get(ref.host, path, null);
            if (status == 401) {
                String token = fetchToken(ref);
                if (token != null) {
                    status = get(ref.host, path, token);
                }
            }
            return status == 200;
        } catch (Exception e) {
            log.warn("仓库查询失败 image={} err={}", image, e.getMessage());
            return false;
        }
    }

    private String fetchToken(RegistryRef ref) throws Exception {
        HttpRequest probe = HttpRequest.newBuilder()
                .uri(URI.create("https://" + ref.host + "/v2/"))
                .timeout(Duration.ofSeconds(5))
                .GET().build();
        HttpResponse<Void> resp = client.send(probe, HttpResponse.BodyHandlers.discarding());
        String challenge = resp.headers().firstValue("WWW-Authenticate").orElse(null);
        if (challenge == null || !challenge.startsWith("Bearer ")) {
            return null;
        }
        String realm = param(challenge, "realm");
        String service = param(challenge, "service");
        if (realm == null) {
            return null;
        }
        String scope = "repository:" + ref.repository + ":pull";
        String url = realm + (realm.contains("?") ? "&" : "?") + "service=" + enc(service) + "&scope=" + enc(scope);
        HttpRequest tokenReq = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .GET().build();
        HttpResponse<String> tokenResp = client.send(tokenReq, HttpResponse.BodyHandlers.ofString());
        if (tokenResp.statusCode() != 200) {
            return null;
        }
        String body = tokenResp.body();
        int i = body.indexOf("\"token\"");
        if (i < 0) {
            return null;
        }
        int start = body.indexOf('"', body.indexOf(':', i) + 1);
        int end = body.indexOf('"', start + 1);
        return start < 0 || end < 0 ? null : body.substring(start + 1, end);
    }

    private int get(String host, String path, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder()
                .uri(URI.create("https://" + host + path))
                .timeout(Duration.ofSeconds(5))
                .header("Accept", "application/vnd.docker.distribution.manifest.v2+json")
                .GET();
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        HttpResponse<Void> resp = client.send(b.build(), HttpResponse.BodyHandlers.discarding());
        return resp.statusCode();
    }

    private String param(String challenge, String name) {
        int i = challenge.indexOf(name + "=");
        if (i < 0) {
            return null;
        }
        int start = i + name.length() + 1;
        char q = challenge.charAt(start);
        if (q == '"') {
            int end = challenge.indexOf('"', start + 1);
            return challenge.substring(start + 1, end);
        }
        int end = challenge.indexOf(',', start);
        return challenge.substring(start, end < 0 ? challenge.length() : end).trim();
    }

    private String enc(String v) {
        return v == null ? "" : java.net.URLEncoder.encode(v, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** 解析 image → host/repository:tag；host 为 null 表示本地镜像名。 */
    private RegistryRef parse(String image) {
        if (image == null || image.isBlank()) {
            return null;
        }
        String name = image;
        String host = null;
        int slash = name.indexOf('/');
        if (slash > 0) {
            String first = name.substring(0, slash);
            if (first.contains(".") || first.contains(":") || "localhost".equals(first)) {
                host = first;
                name = name.substring(slash + 1);
            }
        }
        int colon = name.lastIndexOf(':');
        if (colon < 0) {
            name = name + ":latest";
        }
        return new RegistryRef(host, name);
    }

    private record RegistryRef(String host, String repository) {
    }
}
