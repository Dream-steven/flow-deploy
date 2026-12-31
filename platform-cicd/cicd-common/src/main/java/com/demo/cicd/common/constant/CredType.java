package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 凭证类型：GIT_SSH/GIT_HTTPS/REGISTRY/KUBECONFIG/SSH_HOST/SONAR_TOKEN
 */
public enum CredType {
    GIT_SSH, GIT_HTTPS, REGISTRY, KUBECONFIG, SSH_HOST, SONAR_TOKEN;

    public static CredType of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
