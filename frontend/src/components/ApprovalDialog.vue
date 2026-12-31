<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { approve, reject } from '@/api/approval'
import type { FormInstance, FormRules } from 'element-plus'

const props = defineProps<{
  modelValue: boolean
  approvalId: number
  mode: 'approve' | 'reject'
  executionId?: number
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'success'): void
}>()

const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive({ comment: '' })

const rules: FormRules = {
  comment: [
    {
      validator: (_rule, value: string, callback) => {
        if (props.mode === 'reject' && !value.trim()) {
          callback(new Error('驳回时必须填写审批意见'))
        } else if (value.length > 512) {
          callback(new Error('审批意见不能超过 512 字'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

watch(
  () => props.modelValue,
  (val) => {
    if (val) {
      form.comment = ''
    }
  }
)

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (props.mode === 'approve') {
      await approve(props.approvalId, form.comment || undefined)
      ElMessage.success('已通过')
    } else {
      await reject(props.approvalId, form.comment)
      ElMessage.success('已驳回')
    }
    emit('update:modelValue', false)
    emit('success')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="mode === 'approve' ? '审批通过' : '审批驳回'"
    width="480px"
    @update:model-value="emit('update:modelValue', $event)"
    @close="close"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item
        :label="mode === 'approve' ? '审批意见' : '驳回意见'"
        prop="comment"
      >
        <el-input
          v-model="form.comment"
          type="textarea"
          :rows="4"
          maxlength="512"
          show-word-limit
          :placeholder="mode === 'approve' ? '可选，最多 512 字' : '必填，最多 512 字'"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button
        :type="mode === 'approve' ? 'success' : 'danger'"
        :loading="submitting"
        @click="submit"
      >
        {{ mode === 'approve' ? '确认通过' : '确认驳回' }}
      </el-button>
    </template>
  </el-dialog>
</template>
