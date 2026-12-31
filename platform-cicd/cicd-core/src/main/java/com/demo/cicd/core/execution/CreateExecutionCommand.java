package com.demo.cicd.core.execution;

import com.demo.cicd.core.definition.model.ExecVariable;
import lombok.Data;

import java.util.List;

/**
 * 创建执行命令（core 层输入）。
 */
@Data
public class CreateExecutionCommand {

    private String envCode;
    private String refType;
    private String refValue;
    private String version;
    private List<ExecVariable> execVars;
    private String existingImage;
    private String remark;
}
