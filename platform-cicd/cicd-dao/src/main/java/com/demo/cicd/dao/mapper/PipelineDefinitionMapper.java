package com.demo.cicd.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.demo.cicd.dao.entity.PipelineDefinition;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PipelineDefinitionMapper extends BaseMapper<PipelineDefinition> {
}
