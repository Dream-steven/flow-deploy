package com.demo.cicd.core.definition;

import com.demo.cicd.common.constant.StageCode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 输出各阶段 params JSON Schema（供 /stage-schema），前端据此动态渲染。
 */
@Component
public class StageSchemaProvider {

    public List<Map<String, Object>> all() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (StageCode code : StageCode.values()) {
            list.add(schema(code));
        }
        return list;
    }

    public Map<String, Object> schema(StageCode code) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("stageCode", code.name());
        s.put("stageName", code.getDisplayName());
        s.put("seq", code.getSeq());
        s.put("required", code.isRequiredDefault());
        s.put("paramsSchema", paramsSchema(code));
        s.put("example", example(code));
        return s;
    }

    private Map<String, Object> paramsSchema(StageCode code) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        switch (code) {
            case FETCH -> {
                prop(props, "refType", "string", "BRANCH|TAG|COMMIT");
                prop(props, "refValue", "string", null);
                prop(props, "fixedVersion", "string", null);
                prop(props, "depth", "integer", null);
                prop(props, "credentialRef", "string", null);
                prop(props, "submodules", "boolean", null);
                required.add("credentialRef");
            }
            case REVIEW -> {
                prop(props, "tool", "string", "SONAR|SPOTBUGS|PMD|CHECKSTYLE|NONE");
                prop(props, "projectKey", "string", null);
                prop(props, "gateWaitSeconds", "integer", null);
                prop(props, "credentialRef", "string", null);
                required.add("projectKey");
            }
            case PACKAGE -> {
                prop(props, "tool", "string", "MAVEN|GRADLE|NPM");
                prop(props, "jdkVersion", "string", null);
                prop(props, "goals", "array", null);
                prop(props, "artifactPath", "string", null);
                prop(props, "env", "object", null);
                required.add("goals");
            }
            case IMAGE_BUILD -> {
                prop(props, "dockerfile", "string", null);
                prop(props, "contextDir", "string", null);
                prop(props, "imageRepo", "string", null);
                prop(props, "buildArgs", "object", null);
                required.add("imageRepo");
            }
            case IMAGE_PUSH -> {
                prop(props, "credentialRef", "string", null);
                prop(props, "repository", "string", null);
                required.add("repository");
            }
            case DEPLOY -> {
                prop(props, "mode", "string", "K8S|SSH");
                prop(props, "credentialRef", "string", null);
                prop(props, "k8s", "object", null);

                Map<String, Object> sshProps = new LinkedHashMap<>();
                prop(sshProps, "host", "string", null);
                prop(sshProps, "port", "integer", null);
                prop(sshProps, "containerName", "string", null);
                prop(sshProps, "networkMode", "string", "bridge|host");
                prop(sshProps, "restartPolicy", "string", "no|always|on-failure|unless-stopped");
                prop(sshProps, "volumes", "array", null);
                prop(sshProps, "hostPort", "integer", null);
                prop(sshProps, "containerPort", "integer", null);
                prop(sshProps, "env", "object", null);
                props.put("ssh", objectWithProps("SSH 配置（host 网络可挂载宿主机目录）", sshProps));

                Map<String, Object> hcProps = new LinkedHashMap<>();
                prop(hcProps, "type", "string", "DOCKER|HTTP");
                prop(hcProps, "waitSeconds", "integer", null);
                prop(hcProps, "intervalSeconds", "integer", null);
                prop(hcProps, "path", "string", null);
                prop(hcProps, "port", "integer", null);
                props.put("healthCheck", objectWithProps("健康检查", hcProps));

                prop(props, "existingImage", "string", null);
                required.add("healthCheck");
            }
            default -> {
            }
        }
        schema.put("properties", props);
        schema.put("required", required);
        return schema;
    }

    private void prop(Map<String, Object> props, String name, String type, String enumCsv) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", type);
        if (enumCsv != null) {
            p.put("enum", List.of(enumCsv.split("\\|")));
        }
        props.put(name, p);
    }

    private Map<String, Object> objectWithProps(String title, Map<String, Object> subProps) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", "object");
        if (title != null) {
            o.put("title", title);
        }
        o.put("properties", subProps);
        return o;
    }

    private Map<String, Object> example(StageCode code) {
        Map<String, Object> e = new LinkedHashMap<>();
        switch (code) {
            case FETCH -> {
                e.put("refType", "BRANCH");
                e.put("refValue", "main");
                e.put("depth", 1);
                e.put("credentialRef", "git:prod-repo");
                e.put("submodules", false);
            }
            case REVIEW -> {
                e.put("tool", "PMD");
                e.put("projectKey", "demo-service");
                e.put("gateWaitSeconds", 120);
            }
            case PACKAGE -> {
                e.put("tool", "MAVEN");
                e.put("jdkVersion", "17");
                e.put("goals", List.of("clean", "package", "-DskipTests"));
            }
            case IMAGE_BUILD -> {
                e.put("dockerfile", "Dockerfile");
                e.put("contextDir", ".");
                e.put("imageRepo", "harbor.example.com/demo/service");
            }
            case IMAGE_PUSH -> {
                e.put("credentialRef", "docker:harbor");
                e.put("repository", "harbor.example.com/demo/service");
            }
            case DEPLOY -> {
                e.put("mode", "K8S");
                e.put("healthCheck", Map.of("type", "HTTP", "path", "/actuator/health", "port", 8080));
            }
            default -> {
            }
        }
        return e;
    }
}
