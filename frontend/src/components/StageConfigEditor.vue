<script setup lang="ts">
import { ref } from 'vue'
import type { StageCode, StageSchemaItem } from '@/api/types'
import StageConfigField from './StageConfigField.vue'
import type { JsonSchema } from './StageConfigField.vue'

const props = defineProps<{
  schemas: StageSchemaItem[]
  modelValue: Record<string, Record<string, unknown>>
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: Record<string, Record<string, unknown>>): void
}>()

const activeStage = ref('FETCH')

function setField(stageCode: StageCode, key: string, val: unknown) {
  const current = props.modelValue[stageCode] ?? {}
  emit('update:modelValue', {
    ...props.modelValue,
    [stageCode]: { ...current, [key]: val }
  })
}

function stageValue(stageCode: StageCode): Record<string, unknown> {
  return props.modelValue[stageCode] ?? {}
}

function topProperties(schema: StageSchemaItem): Record<string, JsonSchema> {
  const ps = schema.paramsSchema?.properties
  if (ps && typeof ps === 'object') return ps as Record<string, JsonSchema>
  return {}
}

function requiredList(schema: StageSchemaItem): string[] {
  const r = schema.paramsSchema?.required
  return Array.isArray(r) ? (r as string[]) : []
}
</script>

<template>
  <el-tabs v-model="activeStage" type="border-card">
    <el-tab-pane
      v-for="schema in schemas"
      :key="schema.stageCode"
      :label="`${schema.seq}. ${schema.stageName}`"
      :name="schema.stageCode"
    >
      <el-form label-width="180px" label-position="left">
        <StageConfigField
          v-for="(fieldSchema, key) in topProperties(schema)"
          :key="key"
          :schema="fieldSchema"
          :model-value="stageValue(schema.stageCode)[key]"
          :field-label="fieldSchema.title || String(key)"
          :required="requiredList(schema).includes(String(key))"
          @update:model-value="setField(schema.stageCode, String(key), $event)"
        />
      </el-form>
    </el-tab-pane>
  </el-tabs>
</template>
