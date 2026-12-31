package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.GitOperator;
import org.springframework.stereotype.Component;

/**
 * FETCH：真实代码拉取（JGit）。
 */
@Component
public class FetchExecutor implements StageExecutor {

    private final GitOperator gitOperator;

    public FetchExecutor(GitOperator gitOperator) {
        this.gitOperator = gitOperator;
    }

    @Override
    public StageCode supports() {
        return StageCode.FETCH;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        gitOperator.fetch(ctx, log);
    }
}
