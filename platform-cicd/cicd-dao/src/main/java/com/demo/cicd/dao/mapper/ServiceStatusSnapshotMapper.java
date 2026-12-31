package com.demo.cicd.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ServiceStatusSnapshotMapper extends BaseMapper<ServiceStatusSnapshot> {

    /**
     * 只取每个服务最新一条快照（id 自增，MAX(id) 即该服务最后落库的一行），
     * 避免列表页把整张快照表全量查出来再取最新导致的慢查询。
     */
    @Select("<script>" +
            "SELECT * FROM service_status_snapshot WHERE id IN (" +
            "  SELECT MAX(id) FROM service_status_snapshot" +
            "  WHERE service_id IN" +
            "  <foreach collection='ids' item='sid' open='(' separator=',' close=')'>#{sid}</foreach>" +
            "  GROUP BY service_id" +
            ")" +
            "</script>")
    List<ServiceStatusSnapshot> selectLatestByServiceIds(@Param("ids") List<Long> ids);
}
