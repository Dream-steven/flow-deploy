package com.demo.cicd.core.credential;

/**
 * 凭证解析结果：给执行面算子使用，只暴露解密后的 secret，不暴露密文/IV。
 */
public record CredentialSecret(String credType, String username, String secret) {
}
