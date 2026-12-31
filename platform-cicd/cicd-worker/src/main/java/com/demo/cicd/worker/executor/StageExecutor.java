package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.worker.log.LogWriter;

/**
 * 阶段执行器接口：一个实现对应一个阶段，失败抛出 {@code BizException}。
 */
public interface StageExecutor {

    StageCode supports();

    void execute(StageContext ctx, LogWriter log);
}
