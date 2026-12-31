package com.demo.cicd.core.definition.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 执行级变量。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExecVariable {

    private String key;
    private String value;
    private boolean encrypted;
}
