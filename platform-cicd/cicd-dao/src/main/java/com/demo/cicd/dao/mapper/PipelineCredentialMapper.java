package com.demo.cicd.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.demo.cicd.dao.entity.PipelineCredential;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PipelineCredentialMapper extends BaseMapper<PipelineCredential> {
}
