<script setup lang="ts">
import type { PipelineVariable } from '@/api/types'

const props = defineProps<{
  modelValue: PipelineVariable[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: PipelineVariable[]): void
}>()

function add() {
  emit('update:modelValue', [
    ...props.modelValue,
    { key: '', value: '', encrypted: false, description: '' }
  ])
}

function remove(index: number) {
  const arr = [...props.modelValue]
  arr.splice(index, 1)
  emit('update:modelValue', arr)
}

function update(index: number, patch: Partial<PipelineVariable>) {
  const arr = props.modelValue.map((item, i) => (i === index ? { ...item, ...patch } : item))
  emit('update:modelValue', arr)
}
</script>

<template>
  <div class="variable-editor">
    <el-table :data="modelValue" border size="small">
      <el-table-column label="变量名" min-width="180">
        <template #default="{ row, $index }">
          <el-input
            v-model="row.key"
            placeholder="如 APP_NAME"
            @input="update($index, { key: row.key })"
          />
        </template>
      </el-table-column>
      <el-table-column label="变量值" min-width="220">
        <template #default="{ row, $index }">
          <el-input
            v-if="!row.encrypted"
            v-model="row.value"
            placeholder="变量值"
            @input="update($index, { value: row.value })"
          />
          <el-input
            v-else
            v-model="row.value"
            type="password"
            show-password
            placeholder="加密存储"
            @input="update($index, { value: row.value })"
          />
        </template>
      </el-table-column>
      <el-table-column label="加密" width="80" align="center">
        <template #default="{ row, $index }">
          <el-switch
            :model-value="row.encrypted"
            @change="(v: string | number | boolean) => update($index, { encrypted: !!v })"
          />
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="160">
        <template #default="{ row, $index }">
          <el-input
            v-model="row.description"
            placeholder="可选"
            @input="update($index, { description: row.description })"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="remove($index)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-button class="add-btn" type="primary" plain @click="add">新增变量</el-button>
  </div>
</template>

<style scoped>
.add-btn {
  margin-top: 12px;
}
</style>
