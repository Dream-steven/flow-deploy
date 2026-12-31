package com.demo.cicd.common.constant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 六阶段定义：顺序、唯一中文名、必填默认值。
 *
 * <p>阶段中文名以此枚举为唯一来源，前端 StatusTag 的 STAGE_NAMES 必须与之完全一致。</p>
 */
class StageCodeTest {

    @Test
    void sixStagesInFixedOrder() {
        StageCode[] all = StageCode.values();
        assertThat(all).hasSize(6);
        for (int i = 0; i < all.length; i++) {
            assertThat(all[i].getSeq()).isEqualTo(i + 1);
        }
    }

    @Test
    void displayNamesAreTheCanonicalDictionary() {
        assertThat(StageCode.FETCH.getDisplayName()).isEqualTo("代码拉取");
        assertThat(StageCode.REVIEW.getDisplayName()).isEqualTo("代码评审");
        assertThat(StageCode.PACKAGE.getDisplayName()).isEqualTo("构建打包");
        assertThat(StageCode.IMAGE_BUILD.getDisplayName()).isEqualTo("镜像构建");
        assertThat(StageCode.IMAGE_PUSH.getDisplayName()).isEqualTo("镜像推送");
        assertThat(StageCode.DEPLOY.getDisplayName()).isEqualTo("部署发布");
    }

    @Test
    void allStagesRequiredByDefault() {
        for (StageCode c : StageCode.values()) {
            assertThat(c.isRequiredDefault()).isTrue();
        }
    }

    @Test
    void ofIsCaseInsensitiveAndSafe() {
        assertThat(StageCode.of("fetch")).isEqualTo(StageCode.FETCH);
        assertThat(StageCode.of("DEPLOY")).isEqualTo(StageCode.DEPLOY);
        assertThat(StageCode.of("NOPE")).isNull();
    }
}
