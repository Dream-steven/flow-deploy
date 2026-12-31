package com.demo.cicd.core.release;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineRelease;
import com.demo.cicd.dao.mapper.PipelineReleaseMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 快照生成、版本历史、快照链。
 */
@Service
public class ReleaseService {

    private final PipelineReleaseMapper releaseMapper;

    private static final Logger log = LoggerFactory.getLogger(ReleaseService.class);

    public ReleaseService(PipelineReleaseMapper releaseMapper) {
        this.releaseMapper = releaseMapper;
    }

    @Transactional
    public PipelineRelease createSnapshot(PipelineExecution exe, Long releasedBy) {
        if (exe.getVersion() == null || exe.getVersion().isBlank()) {
            throw new BizException(ErrorCode.REL_4006);
        }
        PipelineRelease release = new PipelineRelease();
        // 同环境同版本已存在（典型场景：回滚到旧版本）→ 复用已有快照，避免撞唯一键
        PipelineRelease existing = releaseMapper.selectOne(Wrappers.<PipelineRelease>lambdaQuery()
                .eq(PipelineRelease::getPipelineId, exe.getPipelineId())
                .eq(PipelineRelease::getEnvCode, exe.getEnvCode())
                .eq(PipelineRelease::getVersion, exe.getVersion()));
        if (existing != null) {
            log.info("版本快照已存在，复用 id={} version={} envCode={}", existing.getId(), exe.getVersion(), exe.getEnvCode());
            return existing;
        }
        release.setPipelineId(exe.getPipelineId());
        release.setPipelineKey(exe.getPipelineKey());
        release.setEnvCode(exe.getEnvCode());
        release.setExecutionId(exe.getId());
        release.setSourceReleaseId(exe.getSourceReleaseId());
        release.setVersion(exe.getVersion());
        release.setBuildNo(exe.getBuildNo());
        release.setImage(exe.getImage());
        release.setImageTag(tagOf(exe.getImage()));
        release.setReleasedBy(releasedBy);
        release.setReleaseTime(TimeUtils.now());
        release.setBuildDurationMs(exe.getDurationMs());
        release.setRemark("");
        try {
            releaseMapper.insert(release);
        } catch (Exception e) {
            // 原始异常必须留痕：否则上层只能看到一个笼统的 REL_4005
            log.error("写版本快照失败 executionId={} version={} envCode={} image={}",
                    exe.getId(), exe.getVersion(), exe.getEnvCode(), exe.getImage(), e);
            throw new BizException(ErrorCode.REL_4005);
        }
        return release;
    }

    public PageResult<PipelineRelease> list(PageQuery q, Long pipelineId, String envCode, String version) {
        var wrapper = Wrappers.<PipelineRelease>lambdaQuery()
                .eq(pipelineId != null, PipelineRelease::getPipelineId, pipelineId)
                .eq(envCode != null && !envCode.isBlank(), PipelineRelease::getEnvCode, envCode)
                .eq(version != null && !version.isBlank(), PipelineRelease::getVersion, version);
        Page<PipelineRelease> page = releaseMapper.selectPage(
                new Page<>(q.getPage(), q.getSize()),
                wrapper.orderByDesc(PipelineRelease::getReleaseTime));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    public PipelineRelease detail(Long id) {
        PipelineRelease release = releaseMapper.selectById(id);
        if (release == null) {
            throw new BizException(ErrorCode.REL_4001);
        }
        return release;
    }

    public List<Map<String, Object>> chain(Long id) {
        List<Map<String, Object>> chain = new ArrayList<>();
        Long cur = id;
        int guard = 0;
        while (cur != null && guard++ < 100) {
            PipelineRelease r = releaseMapper.selectById(cur);
            if (r == null) {
                break;
            }
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("releaseId", r.getId());
            node.put("version", r.getVersion());
            node.put("releaseTime", TimeUtils.iso(r.getReleaseTime()));
            chain.add(node);
            cur = r.getSourceReleaseId();
        }
        return chain;
    }

    public PipelineRelease byExecution(Long executionId) {
        return releaseMapper.selectOne(Wrappers.<PipelineRelease>lambdaQuery()
                .eq(PipelineRelease::getExecutionId, executionId)
                .last("LIMIT 1"));
    }

    private String tagOf(String image) {
        if (image == null || !image.contains(":")) {
            return image;
        }
        return image.substring(image.lastIndexOf(':') + 1);
    }
}
