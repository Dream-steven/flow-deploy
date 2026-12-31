<script setup lang="ts">
import {
  Cpu,
  Key,
  List,
  Promotion,
  Reading,
  Stamp,
  Tickets,
  User
} from '@element-plus/icons-vue'

const stages = [
  { code: 'FETCH', name: '代码拉取', type: 'primary', desc: '从 Git 仓库拉取指定分支 / Tag / Commit' },
  { code: 'REVIEW', name: '代码评审', type: 'warning', desc: '静态代码分析（如 PMD），提前发现代码问题' },
  { code: 'PACKAGE', name: '构建打包', type: 'primary', desc: '执行 Maven 等构建命令，产出可运行产物' },
  { code: 'IMAGE_BUILD', name: '镜像构建', type: 'primary', desc: '按 Dockerfile 构建 Docker 镜像' },
  { code: 'IMAGE_PUSH', name: '镜像推送', type: 'success', desc: '把镜像推送到镜像仓库（registry）' },
  { code: 'DEPLOY', name: '部署发布', type: 'success', desc: 'SSH 到目标主机拉取镜像并启动容器' }
]

const roles = [
  { name: '系统管理员', desc: '管理用户、环境、平台配置、凭证，可审批与执行全部操作' },
  { name: '开发者', desc: '新建 / 编辑流水线、提交执行、管理凭证' },
  { name: '审批人', desc: '处理生产环境部署审批' },
  { name: '只读用户', desc: '查看总览、流水线、执行记录与日志' }
]
</script>

<template>
  <div class="page-container">
    <div class="hero">
      <el-icon class="hero-icon"><Promotion /></el-icon>
      <div>
        <h2>FlowDeploy 使用说明</h2>
        <p class="hero-sub">轻量级 CI/CD 平台 · 从代码拉取到一键部署</p>
      </div>
    </div>

    <div class="grid grid-2">
      <div class="page-card">
        <div class="block-title"><el-icon><Cpu /></el-icon> 平台是什么</div>
        <p class="block-text">
          FlowDeploy 把一次「代码交付」拆成 6 个标准阶段自动执行，全程可看日志、可审批、可重试，
          最终把应用以 Docker 镜像的方式发布到目标主机。
        </p>
        <el-timeline>
          <el-timeline-item
            v-for="s in stages"
            :key="s.code"
            :timestamp="s.name"
            :type="s.type"
            placement="top"
          >
            {{ s.desc }}
          </el-timeline-item>
        </el-timeline>
      </div>

      <div class="page-card">
        <div class="block-title"><el-icon><Reading /></el-icon> 快速上手（5 步）</div>
        <el-steps direction="vertical" :active="5" finish-status="success" space="50px">
          <el-step title="配置凭证" description="在「凭证管理」里添加 Git 仓库、镜像仓库、SSH 主机等密钥" />
          <el-step title="新建流水线" description="在「流水线」里绑定代码仓库，勾选并配置 6 个阶段" />
          <el-step title="提交执行" description="在「执行记录」里选择流水线与环境，填写分支/版本后提交" />
          <el-step title="查看日志" description="进入执行详情，点任意阶段即可在弹窗里实时查看运行日志" />
          <el-step title="审批与部署" description="生产环境部署需在「审批中心」通过后自动继续" />
        </el-steps>
      </div>
    </div>

    <div class="grid grid-3">
      <div class="page-card center-card">
        <el-icon class="tile-icon" color="#409eff"><Key /></el-icon>
        <div class="tile-title">凭证管理</div>
        <div class="tile-text">加密保存 Git / 镜像仓库 / SSH 密钥，流水线按引用名调用</div>
      </div>
      <div class="page-card center-card">
        <el-icon class="tile-icon" color="#67c23a"><List /></el-icon>
        <div class="tile-title">执行记录</div>
        <div class="tile-text">每次交付一条记录，阶段状态实时刷新，失败可从失败阶段重试</div>
      </div>
      <div class="page-card center-card">
        <el-icon class="tile-icon" color="#e6a23c"><Stamp /></el-icon>
        <div class="tile-title">审批中心</div>
        <div class="tile-text">生产环境部署前需要审批人通过，保障发布安全</div>
      </div>
    </div>

    <div class="grid grid-2">
      <div class="page-card">
        <div class="block-title"><el-icon><Tickets /></el-icon> 六个阶段说明</div>
        <el-table :data="stages" border size="small">
          <el-table-column prop="name" label="阶段" width="100" />
          <el-table-column prop="code" label="标识" width="130" />
          <el-table-column prop="desc" label="作用" />
        </el-table>
      </div>

      <div class="page-card">
        <div class="block-title"><el-icon><User /></el-icon> 角色权限</div>
        <el-table :data="roles" border size="small">
          <el-table-column prop="name" label="角色" width="110" />
          <el-table-column prop="desc" label="能做什么" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.hero {
  display: flex;
  align-items: center;
  gap: 16px;
  background: linear-gradient(135deg, #1a2440 0%, #2b4a8b 100%);
  border-radius: 12px;
  padding: 26px 28px;
  color: #fff;
  margin-bottom: 16px;
  box-shadow: 0 6px 20px rgba(26, 36, 64, 0.24);
}
.hero-icon {
  font-size: 42px;
  color: #6cb1ff;
  filter: drop-shadow(0 0 8px rgba(108, 177, 255, 0.6));
}
.hero h2 {
  margin: 0 0 4px;
  font-size: 20px;
}
.hero-sub {
  margin: 0;
  color: rgba(255, 255, 255, 0.72);
  font-size: 13px;
}

.grid {
  display: grid;
  gap: 16px;
  margin-bottom: 16px;
  align-items: stretch;
}
.grid-2 {
  grid-template-columns: 1fr 1fr;
}
.grid-3 {
  grid-template-columns: 1fr 1fr 1fr;
}
@media (max-width: 980px) {
  .grid-2,
  .grid-3 {
    grid-template-columns: 1fr;
  }
}

.block-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 14px;
}
.block-text {
  color: #606266;
  font-size: 13px;
  line-height: 1.7;
  margin: 0 0 14px;
}
.center-card {
  text-align: center;
  padding: 22px 18px;
}
.tile-icon {
  font-size: 32px;
  margin-bottom: 10px;
}
.tile-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 6px;
}
.tile-text {
  color: #909399;
  font-size: 13px;
  line-height: 1.6;
}
</style>
