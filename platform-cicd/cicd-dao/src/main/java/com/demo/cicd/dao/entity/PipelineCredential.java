package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 凭证（密文存储）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_credential")
public class PipelineCredential extends BaseEntity {

    private String credentialRef;
    private String credType;
    private String username;
    private byte[] secretCipher;
    private byte[] secretIv;
    private Integer secretVersion;
    private String fingerprint;
    private Long ownerId;
    private Integer enabled;
    private String remark;
}
