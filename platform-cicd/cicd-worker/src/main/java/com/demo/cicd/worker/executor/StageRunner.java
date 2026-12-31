package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.log.LogWriter;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 阶段执行分发器：按 StageCode 路由到对应 {@link StageExecutor}。
 * 阶段本身不吞异常——失败由 ExecutionConsumer 统一收口为 FAILED。
 */
@Component
public class StageRunner {

    private final Map<StageCode, StageExecutor> executors = new EnumMap<>(StageCode.class);

    public StageRunner(List<StageExecutor> executorList) {
        for (StageExecutor e : executorList) {
            executors.put(e.supports(), e);
        }
    }

    public void run(StageContext ctx, LogWriter log) {
        StageCode code = ctx.stage();
        log.out("开始执行阶段 [" + code.getDisplayName() + "] buildNo=" + ctx.buildNo());
        StageExecutor executor = executors.get(code);
        if (executor == null) {
            throw new BizException(ErrorCode.STAGE_3108, "缺少阶段执行器: " + code);
        }
        executor.execute(ctx, log);
        log.out("阶段 [" + code.getDisplayName() + "] 执行成功");
    }
}
