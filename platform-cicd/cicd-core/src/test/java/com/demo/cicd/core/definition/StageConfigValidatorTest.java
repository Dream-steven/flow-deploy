package com.demo.cicd.core.definition;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.definition.model.StageDefinition;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 阶段配置校验验收：覆盖 PIPE_2001 / 2002 / 2003 / 2004 / 2005 / 2010。
 */
class StageConfigValidatorTest {

    private final StageConfigValidator validator = new StageConfigValidator();

    @Test
    void acceptsValidConfig() {
        assertThatCode(() -> validator.validate(valid())).doesNotThrowAnyException();
    }

    @Test
    void missingStageRejected() {
        Map<String, StageDefinition> m = valid();
        m.remove("DEPLOY");
        assertBiz(m, ErrorCode.PIPE_2001);
    }

    @Test
    void unknownStageKeyRejected() {
        Map<String, StageDefinition> m = valid();
        m.remove("DEPLOY");
        m.put("DEPLOY_X", stage(true, deployParams()));
        assertBiz(m, ErrorCode.PIPE_2001);
    }

    @Test
    void fetchMissingCredentialRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("FETCH").getParams().remove("credentialRef");
        assertBiz(m, ErrorCode.PIPE_2002);
    }

    @Test
    void packageEmptyGoalsRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("PACKAGE").getParams().put("goals", List.of());
        assertBiz(m, ErrorCode.PIPE_2002);
    }

    @Test
    void deployK8sWithoutK8sRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("DEPLOY").getParams().remove("k8s");
        assertBiz(m, ErrorCode.PIPE_2002);
    }

    @Test
    void deploySshWithoutSshRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("DEPLOY").getParams().put("mode", "SSH");
        m.get("DEPLOY").getParams().remove("k8s");
        assertBiz(m, ErrorCode.PIPE_2002);
    }

    @Test
    void imageBuildOffWithoutExistingImageRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("IMAGE_BUILD").setEnabled(false);
        assertBiz(m, ErrorCode.PIPE_2003);
    }

    @Test
    void imageBuildOffWithExistingImageAccepted() {
        Map<String, StageDefinition> m = valid();
        m.get("IMAGE_BUILD").setEnabled(false);
        m.get("DEPLOY").getParams().put("existingImage", "reg/app:v1.0.0");
        assertThatCode(() -> validator.validate(m)).doesNotThrowAnyException();
    }

    @Test
    void fetchOffWithoutFixedVersionRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("FETCH").setEnabled(false);
        assertBiz(m, ErrorCode.PIPE_2004);
    }

    @Test
    void fetchOffWithFixedVersionAccepted() {
        Map<String, StageDefinition> m = valid();
        m.get("FETCH").setEnabled(false);
        m.get("FETCH").getParams().put("fixedVersion", "v1.0.0");
        assertThatCode(() -> validator.validate(m)).doesNotThrowAnyException();
    }

    @Test
    void zeroTimeoutRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("PACKAGE").setTimeoutMinutes(0);
        assertBiz(m, ErrorCode.PIPE_2005);
    }

    @Test
    void excessiveTimeoutRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("PACKAGE").setTimeoutMinutes(1441);
        assertBiz(m, ErrorCode.PIPE_2005);
    }

    @Test
    void reviewOffRejected() {
        Map<String, StageDefinition> m = valid();
        m.get("REVIEW").setEnabled(false);
        assertBiz(m, ErrorCode.PIPE_2010);
    }

    private void assertBiz(Map<String, StageDefinition> m, ErrorCode expected) {
        assertThatThrownBy(() -> validator.validate(m))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(expected);
    }

    private Map<String, StageDefinition> valid() {
        Map<String, StageDefinition> m = new LinkedHashMap<>();
        m.put("FETCH", stage(true, params("refType", "BRANCH", "credentialRef", "git:repo")));
        m.put("REVIEW", stage(true, params("tool", "SONAR", "projectKey", "demo")));
        m.put("PACKAGE", stage(true, packageParams()));
        m.put("IMAGE_BUILD", stage(true, params("dockerfile", "Dockerfile", "contextDir", ".", "imageRepo", "reg/app")));
        m.put("IMAGE_PUSH", stage(true, params("credentialRef", "docker:harbor", "repository", "reg/app")));
        m.put("DEPLOY", stage(true, deployParams()));
        return m;
    }

    private Map<String, Object> packageParams() {
        Map<String, Object> p = params("tool", "MAVEN");
        p.put("goals", List.of("clean", "package"));
        return p;
    }

    private Map<String, Object> deployParams() {
        Map<String, Object> p = params("mode", "K8S", "healthCheck", "HTTP");
        p.put("k8s", Map.of("namespace", "prod"));
        return p;
    }

    private StageDefinition stage(boolean enabled, Map<String, Object> params) {
        StageDefinition d = new StageDefinition();
        d.setEnabled(enabled);
        d.setTimeoutMinutes(15);
        d.setParams(params);
        return d;
    }

    private Map<String, Object> params(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i].toString(), kv[i + 1]);
        }
        return m;
    }
}
