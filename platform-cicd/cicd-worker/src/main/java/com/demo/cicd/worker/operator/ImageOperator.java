package com.demo.cicd.worker.operator;

import java.util.Map;
import java.util.function.Consumer;

/**
 * 镜像算子：build / push / exists。双实现（docker-java 默认，docker CLI 回退）。
 */
public interface ImageOperator {

    /** 实现标识：docker-java / docker-cli。 */
    String name();

    /**
     * 构建镜像。
     *
     * @param image      目标镜像名（repo:tag）
     * @param dockerfile Dockerfile 相对 context 的路径
     * @param contextDir 构建上下文目录
     * @param buildArgs  构建参数
     * @param log        逐行日志回调
     */
    void build(String image, String dockerfile, String contextDir,
               Map<String, String> buildArgs, Consumer<String> log);

    /**
     * 推送镜像。
     *
     * @param username 仓库账号，可为 null（匿名）
     * @param password 仓库密码，可为 null
     */
    void push(String image, String username, String password, Consumer<String> log);

    /** 镜像是否存在（本地 daemon）。 */
    boolean exists(String image);
}
