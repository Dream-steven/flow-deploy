package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.credential.CredentialSecret;
import com.demo.cicd.core.credential.CredentialService;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.ImageOperator;
import com.demo.cicd.worker.operator.ImageOperatorSelector;
import org.springframework.stereotype.Component;

/**
 * IMAGE_PUSH：真实镜像推送（走远程 docker daemon，仓库凭据来自 REGISTRY 凭证）。
 */
@Component
public class ImagePushExecutor implements StageExecutor {

    private final ImageOperatorSelector selector;
    private final CredentialService credentialService;

    public ImagePushExecutor(ImageOperatorSelector selector, CredentialService credentialService) {
        this.selector = selector;
        this.credentialService = credentialService;
    }

    @Override
    public StageCode supports() {
        return StageCode.IMAGE_PUSH;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        String image = ctx.var("IMAGE");
        if (image == null || image.isBlank()) {
            throw new BizException(ErrorCode.STAGE_3106, "变量未定义: IMAGE");
        }

        String username = null;
        String password = null;
        String ref = ctx.paramStr("credentialRef");
        if (ref != null && !ref.isBlank()) {
            CredentialSecret cs = credentialService.getByRef(ref);
            username = cs.username();
            password = cs.secret();
        }

        ImageOperator op = selector.select();
        log.out("镜像推送开始 image=" + image + " via " + op.name());
        op.push(image, username, password, log::out);
        log.out("镜像推送完成 " + image);
    }
}
