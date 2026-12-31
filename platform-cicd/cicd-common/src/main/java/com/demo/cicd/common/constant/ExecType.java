package com.demo.cicd.common.constant;

/**
 * 执行类型：NORMAL 正常 / ROLLBACK 回滚
 */
public enum ExecType {
    NORMAL, ROLLBACK;

    public static ExecType of(String name) {
        return name == null ? null : valueOf(name);
    }
}
