<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createPipeline,
  getPipeline,
  getStageSchema,
  updatePipeline
} from '@/api/pipeline'
import type {
  PipelineCreateRequest,
  PipelineVariable,
  RepoType,
  StageSchemaItem
} from '@/api/types'
import StageConfigEditor from '@/components/StageConfigEditor.vue'
import VariableEditor from '@/components/VariableEditor.vue'
import { STAGE_NAMES } from '@/components/StatusTag.vue'

const route = useRoute()
const router = useRouter()
const isEdit = computed(() => route.name === 'PipelineEdit')
const pipelineId = computed(() => (route.params.id ? Number(route.params.id) : null))

const loading = ref(false)
const saving = ref(false)
const activeTab = ref('basic')

const form = reactive({
  pipelineKey: '',
  name: '',
  description: '',
  repoType: 'GITLAB' as RepoType,
  repoUrl: '',
  defaultBranch: '',
  credentialRef: ''
})

const trigger = reactive({
  cron: '',
  cronEnabled: false,
  webhookEnabled: false,
  webhookSecret: '',
  allowedBranches: [] as string[]
})

const stageConfig = ref<Record<string, Record<string, unknown>>>({})
const pipelineVars = ref<PipelineVariable[]>([])
const schemas = ref<StageSchemaItem[]>([])

// 新建时的默认 schema（附录A），编辑时以后端 /stage-schema 为准
const DEFAULT_STAGE_SCHEMA: StageSchemaItem[] = [
  {
    stageCode: 'FETCH',
    stageName: STAGE_NAMES.FETCH,
    seq: 1,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['refType', 'credentialRef'],
      properties: {
        refType: { type: 'string', title: '引用类型', enum: ['BRANCH', 'TAG', 'COMMIT'] },
        refValue: { type: 'string', title: '引用值' },
        fixedVersion: { type: 'string', title: '固定版本' },
        depth: { type: 'integer', title: '克隆深度', default: 1 },
        credentialRef: { type: 'string', title: '凭证引用' },
        submodules: { type: 'boolean', title: '拉取子模块', default: false }
      }
    },
    example: {}
  },
  {
    stageCode: 'REVIEW',
    stageName: STAGE_NAMES.REVIEW,
    seq: 2,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['tool', 'projectKey'],
      properties: {
        tool: { type: 'string', title: '工具', enum: ['SONAR'] },
        projectKey: { type: 'string', title: '项目标识' },
        gateWaitSeconds: { type: 'integer', title: '门禁等待秒数', default: 120 },
        credentialRef: { type: 'string', title: '凭证引用' }
      }
    },
    example: {}
  },
  {
    stageCode: 'PACKAGE',
    stageName: STAGE_NAMES.PACKAGE,
    seq: 3,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['tool', 'goals'],
      properties: {
        tool: { type: 'string', title: '构建工具', enum: ['MAVEN', 'GRADLE', 'NPM'] },
        jdkVersion: { type: 'string', title: 'JDK 版本' },
        goals: { type: 'array', title: '构建目标', items: { type: 'string' } },
        artifactPath: { type: 'string', title: '产物路径' },
        env: { type: 'object', title: '环境变量', additionalProperties: { type: 'string' } }
      }
    },
    example: {}
  },
  {
    stageCode: 'IMAGE_BUILD',
    stageName: STAGE_NAMES.IMAGE_BUILD,
    seq: 4,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['dockerfile', 'contextDir', 'imageRepo'],
      properties: {
        dockerfile: { type: 'string', title: 'Dockerfile' },
        contextDir: { type: 'string', title: '构建上下文目录' },
        imageRepo: { type: 'string', title: '镜像仓库' },
        buildArgs: {
          type: 'object',
          title: '构建参数',
          additionalProperties: { type: 'string' }
        }
      }
    },
    example: {}
  },
  {
    stageCode: 'IMAGE_PUSH',
    stageName: STAGE_NAMES.IMAGE_PUSH,
    seq: 5,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['credentialRef', 'repository'],
      properties: {
        credentialRef: { type: 'string', title: '凭证引用' },
        repository: { type: 'string', title: '仓库地址' }
      }
    },
    example: {}
  },
  {
    stageCode: 'DEPLOY',
    stageName: STAGE_NAMES.DEPLOY,
    seq: 6,
    required: true,
    paramsSchema: {
      type: 'object',
      required: ['mode', 'healthCheck'],
      properties: {
        mode: { type: 'string', title: '部署方式', enum: ['K8S', 'SSH'] },
        credentialRef: { type: 'string', title: '凭证引用' },
        k8s: {
          type: 'object',
          title: 'K8s 配置',
          properties: {
            namespace: { type: 'string', title: '命名空间' },
            deployment: { type: 'string', title: 'Deployment' },
            container: { type: 'string', title: '容器名' }
          }
        },
        ssh: {
          type: 'object',
          title: 'SSH 配置',
          properties: {
            host: { type: 'string', title: '主机' },
            port: { type: 'integer', title: '端口' },
            user: { type: 'string', title: '用户' },
            credentialRef: { type: 'string', title: '凭证引用' },
            releaseDir: { type: 'string', title: '发布目录' },
            startCommand: { type: 'string', title: '启动命令' },
            stopCommand: { type: 'string', title: '停止命令' }
          }
        },
        healthCheck: {
          type: 'object',
          title: '健康检查',
          properties: {
            type: { type: 'string', title: '类型', enum: ['HTTP', 'TCP'] },
            path: { type: 'string', title: '路径' },
            port: { type: 'integer', title: '端口' },
            expectCode: { type: 'integer', title: '期望状态码' },
            timeoutSeconds: { type: 'integer', title: '超时秒数' },
            retries: { type: 'integer', title: '重试次数' }
          }
        },
        existingImage: { type: 'string', title: '指定已有镜像' }
      }
    },
    example: {}
  }
]

async function load() {
  loading.value = true
  try {
    if (isEdit.value && pipelineId.value) {
      const [detail, schema] = await Promise.all([
        getPipeline(pipelineId.value),
        getStageSchema(pipelineId.value)
      ])
      form.pipelineKey = detail.pipelineKey
      form.name = detail.name
      form.description = detail.description ?? ''
      form.repoType = detail.repoType
      form.repoUrl = detail.repoUrl
      form.defaultBranch = detail.defaultBranch ?? ''
      form.credentialRef = detail.credentialRef ?? ''
      stageConfig.value = detail.stageConfig ?? {}
      pipelineVars.value = detail.pipelineVars ?? []
      trigger.cron = detail.triggerConfig?.cron ?? ''
      trigger.cronEnabled = detail.triggerConfig?.cronEnabled ?? false
      trigger.webhookEnabled = detail.triggerConfig?.webhookEnabled ?? false
      trigger.webhookSecret = detail.triggerConfig?.webhookSecret ?? ''
      trigger.allowedBranches = detail.triggerConfig?.allowedBranches ?? []
      schemas.value = schema
    } else {
      schemas.value = DEFAULT_STAGE_SCHEMA
    }
  } finally {
    loading.value = false
  }
}

function buildPayload(): PipelineCreateRequest {
  const payload: PipelineCreateRequest = {
    pipelineKey: form.pipelineKey,
    name: form.name,
    description: form.description || undefined,
    repoType: form.repoType,
    repoUrl: form.repoUrl,
    defaultBranch: form.defaultBranch || undefined,
    credentialRef: form.credentialRef || undefined,
    stageConfig: stageConfig.value,
    pipelineVars: pipelineVars.value,
    triggerConfig: {
      cron: trigger.cron || undefined,
      cronEnabled: trigger.cronEnabled,
      webhookEnabled: trigger.webhookEnabled,
      webhookSecret:
        trigger.webhookSecret && trigger.webhookSecret !== '****' ? trigger.webhookSecret : undefined,
      allowedBranches: trigger.allowedBranches
    }
  }
  return payload
}

function validate(): string | null {
  if (!isEdit.value && !/^[a-z][a-z0-9-]{2,63}$/.test(form.pipelineKey)) {
    return '流水线标识需以小写字母开头，仅含小写字母/数字/连字符，长度 3-64'
  }
  if (!form.name.trim()) return '请填写流水线名称'
  if (!form.repoUrl.trim()) return '请填写仓库地址'
  return null
}

async function save() {
  const err = validate()
  if (err) {
    ElMessage.warning(err)
    return
  }
  saving.value = true
  try {
    if (isEdit.value && pipelineId.value) {
      await updatePipeline(pipelineId.value, buildPayload())
      ElMessage.success('保存成功')
    } else {
      await createPipeline(buildPayload())
      ElMessage.success('创建成功')
    }
    router.push('/pipelines')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container" v-loading="loading">
    <div class="page-card">
      <div class="page-head">
        <h2>{{ isEdit ? '编辑流水线' : '新建流水线' }}</h2>
        <div>
          <el-button @click="router.push('/pipelines')">取消</el-button>
          <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        </div>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane label="基础信息" name="basic">
          <el-form label-width="120px" style="max-width: 640px">
            <el-form-item label="流水线标识" required>
              <el-input v-model="form.pipelineKey" :disabled="isEdit" placeholder="如 demo-app" />
            </el-form-item>
            <el-form-item label="名称" required>
              <el-input v-model="form.name" placeholder="流水线名称" />
            </el-form-item>
            <el-form-item label="描述">
              <el-input v-model="form.description" type="textarea" :rows="2" />
            </el-form-item>
            <el-form-item label="仓库类型" required>
              <el-select v-model="form.repoType" style="width: 100%">
                <el-option label="GitLab" value="GITLAB" />
                <el-option label="GitHub" value="GITHUB" />
                <el-option label="Gitee" value="GITEE" />
                <el-option label="其他" value="OTHER" />
              </el-select>
            </el-form-item>
            <el-form-item label="仓库地址" required>
              <el-input v-model="form.repoUrl" placeholder="https://..." />
            </el-form-item>
            <el-form-item label="默认分支">
              <el-input v-model="form.defaultBranch" placeholder="如 main" />
            </el-form-item>
            <el-form-item label="凭证引用">
              <el-input v-model="form.credentialRef" placeholder="如 git:xxx" />
            </el-form-item>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="阶段配置" name="stages">
          <StageConfigEditor v-model="stageConfig" :schemas="schemas" />
        </el-tab-pane>

        <el-tab-pane label="变量" name="vars">
          <el-alert
            title="变量支持加密存储；加密变量值以 **** 展示，修改时需重新输入"
            type="info"
            :closable="false"
            class="vars-tip"
          />
          <VariableEditor v-model="pipelineVars" />
        </el-tab-pane>

        <el-tab-pane label="触发" name="trigger">
          <el-form label-width="140px" style="max-width: 640px">
            <el-form-item label="定时触发">
              <el-switch v-model="trigger.cronEnabled" />
            </el-form-item>
            <el-form-item v-if="trigger.cronEnabled" label="Cron 表达式">
              <el-input v-model="trigger.cron" placeholder="如 0 0 2 * * ?" />
            </el-form-item>
            <el-form-item label="Webhook 触发">
              <el-switch v-model="trigger.webhookEnabled" />
            </el-form-item>
            <el-form-item v-if="trigger.webhookEnabled" label="Webhook 密钥">
              <el-input v-model="trigger.webhookSecret" type="password" show-password placeholder="可选" />
            </el-form-item>
            <el-form-item v-if="trigger.webhookEnabled" label="允许的分支">
              <el-select
                v-model="trigger.allowedBranches"
                multiple
                filterable
                allow-create
                default-first-option
                placeholder="输入分支名后回车"
                style="width: 100%"
              />
            </el-form-item>
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.page-head h2 {
  margin: 0;
  font-size: 18px;
}
.vars-tip {
  margin-bottom: 12px;
}
</style>
