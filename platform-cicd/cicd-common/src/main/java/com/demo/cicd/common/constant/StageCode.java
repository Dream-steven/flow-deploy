package com.demo.cicd.common.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 六阶段定义：顺序即执行顺序，seq 固定不可前移。
 */
@Getter
@AllArgsConstructor
public enum StageCode {
    FETCH("代码拉取", 1, true),
    REVIEW("代码评审", 2, true),
    PACKAGE("构建打包", 3, true),
    IMAGE_BUILD("镜像构建", 4, true),
    IMAGE_PUSH("镜像推送", 5, true),
    DEPLOY("部署发布", 6, true);

    private final String displayName;
    private final int seq;
    private final boolean requiredDefault;

    public static StageCode of(String code) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(code))
                .findFirst()
                .orElse(null);
    }
}
