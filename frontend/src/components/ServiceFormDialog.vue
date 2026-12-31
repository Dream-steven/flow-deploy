<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { createService, updateService } from '@/api/service'
import { listEnvs } from '@/api/env'
import type { Env, ServiceListItem } from '@/api/types'

const props = defineProps<{
  modelValue: boolean
  service: ServiceListItem | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'saved'): void
}>()

const isEdit = computed(() => !!props.service)
const envs = ref<Env[]>([])
const submitting = ref(false)

const form = reactive({
  serviceCode: '',
  serviceName: '',
  envCode: '',
  projectName: '',
  deployType: 2,
  targetHost: '',
  targetRef: '',
  containerName: '',
  healthUrl: '',
  workerTag: 'docker-worker-1',
  owner: '',
  remark: ''
})

watch(
  () => props.modelValue,
  (v) => {
    if (!v) return
    const s = props.service
    form.serviceCode = s?.serviceCode ?? ''
    form.serviceName = s?.serviceName ?? ''
    form.envCode = s?.envCode ?? ''
    form.projectName = s?.projectName ?? ''
    form.deployType = s?.deployType ?? 2
    form.targetHost = s?.targetHost ?? ''
    form.targetRef = s?.targetRef ?? ''
    form.containerName = s?.containerName ?? ''
    form.healthUrl = s?.healthUrl ?? ''
    form.workerTag = s?.workerTag ?? 'docker-worker-1'
    form.owner = s?.owner ?? ''
    form.remark = s?.remark ?? ''
    if (envs.value.length === 0) void loadEnvs()
  }
)

async function loadEnvs() {
  try {
    envs.value = await listEnvs()
  } catch {
    // 忽略
  }
}

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  if (!form.serviceName.trim()) {
    ElMessage.warning('请填写服务名称')
    return
  }
  if (!isEdit.value && !form.envCode) {
    ElMessage.warning('请选择环境')
    return
  }
  submitting.value = true
  try {
    const payload = {
      serviceCode: form.serviceCode || undefined,
      serviceName: form.serviceName,
      envCode: form.envCode,
      projectName: form.projectName || undefined,
      deployType: form.deployType,
      targetHost: form.targetHost || undefined,
      targetRef: form.targetRef || undefined,
      containerName: form.containerName || undefined,
      healthUrl: form.healthUrl || undefined,
      workerTag: form.workerTag || undefined,
      owner: form.owner || undefined,
      remark: form.remark || undefined
    }
    if (isEdit.value && props.service) {
      await updateService(props.service.id, payload)
    } else {
      await createService(payload)
    }
    ElMessage.success(isEdit.value ? '已保存' : '已登记')
    close()
    emit('saved')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? '编辑服务' : '登记服务'"
    width="680px"
    :close-on-click-modal="false"
    append-to-body
    @update:model-value="close"
  >
    <div class="form-scroll">
      <el-form label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="服务编码" :required="!isEdit">
              <el-input v-model="form.serviceCode" :disabled="isEdit" placeholder="留空则按服务名生成" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="服务名称" required>
              <el-input v-model="form.serviceName" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="环境" :required="!isEdit">
              <el-select v-model="form.envCode" :disabled="isEdit" style="width: 100%">
                <el-option v-for="e in envs" :key="e.envCode" :label="e.envName" :value="e.envCode" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="项目名称">
              <el-input v-model="form.projectName" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="部署类型">
              <el-radio-group v-model="form.deployType">
                <el-radio-button :value="1">SSH</el-radio-button>
                <el-radio-button :value="2">Docker</el-radio-button>
                <el-radio-button :value="3">K8s</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="采集标签">
              <el-input v-model="form.workerTag" placeholder="docker-worker-1" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="目标主机">
              <el-input v-model="form.targetHost" placeholder="192.168.x.x" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标引用">
              <el-input v-model="form.targetRef" placeholder="容器名 / Pod" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="容器名">
              <el-input v-model="form.containerName" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="负责人">
              <el-input v-model="form.owner" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="健康检查">
          <el-input v-model="form.healthUrl" placeholder="http://host:port/actuator/health" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="256" show-word-limit />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.form-scroll {
  max-height: calc(90vh - 180px);
  overflow-y: auto;
  padding-right: 4px;
}
</style>
