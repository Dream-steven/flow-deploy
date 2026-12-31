package com.demo.cicd.core.queue;

/**
 * 异常分类：基础设施异常（可自动重投） vs 业务异常（不可重投）。
 */
public final class RetryClassifier {

    private RetryClassifier() {
    }

    public static boolean isInfrastructure(Throwable e) {
        if (e == null) {
            return false;
        }
        if (e instanceof org.springframework.dao.DataAccessResourceFailureException
                || e instanceof org.springframework.amqp.AmqpException
                || e instanceof java.io.IOException) {
            return true;
        }
        return isInfrastructure(e.getCause());
    }
}
