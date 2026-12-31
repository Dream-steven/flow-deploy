package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.MavenOperator;
import org.springframework.stereotype.Component;

/**
 * PACKAGE：真实构建打包（Maven），回传 ARTIFACT_PATH。
 */
@Component
public class PackageExecutor implements StageExecutor {

    private final MavenOperator mavenOperator;

    public PackageExecutor(MavenOperator mavenOperator) {
        this.mavenOperator = mavenOperator;
    }

    @Override
    public StageCode supports() {
        return StageCode.PACKAGE;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        mavenOperator.build(ctx, log);
    }
}
