<script setup lang="ts">
import { computed } from 'vue'

// 简化 JSON Schema 节点类型
export interface JsonSchema {
  type?: string | string[]
  title?: string
  description?: string
  enum?: unknown[]
  default?: unknown
  properties?: Record<string, JsonSchema>
  required?: string[]
  items?: JsonSchema
  additionalProperties?: JsonSchema | boolean
  minimum?: number
  maximum?: number
}

defineOptions({ name: 'StageConfigField' })

const props = withDefaults(
  defineProps<{
    schema: JsonSchema
    modelValue: unknown
    fieldLabel?: string
    required?: boolean
  }>(),
  { fieldLabel: '', required: false }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: unknown): void
}>()

const emitVal = (v: unknown) => emit('update:modelValue', v)

const typeList = computed<string[]>(() => {
  const t = props.schema?.type
  if (!t) return []
  return Array.isArray(t) ? t : [t]
})
const typeIs = (t: string) => typeList.value.includes(t)

const hasEnum = computed(() => Array.isArray(props.schema?.enum) && props.schema.enum.length > 0)
const isBoolean = computed(() => typeIs('boolean'))
const isNumber = computed(() => typeIs('integer') || typeIs('number'))
const isObject = computed(() => typeIs('object'))
const isArray = computed(() => typeIs('array'))
const hasProperties = computed(() => isObject.value && !!props.schema?.properties)
const isMap = computed(
  () => isObject.value && !props.schema?.properties && !!props.schema?.additionalProperties
)

const isSensitive = computed(() => /secret|password|token/i.test(props.fieldLabel))

const objValue = computed<Record<string, unknown>>(() => {
  const v = props.modelValue
  return v && typeof v === 'object' && !Array.isArray(v) ? (v as Record<string, unknown>) : {}
})

const itemSchema = computed<JsonSchema>(() => props.schema?.items ?? {})
const itemIsObject = computed(() => {
  const it = itemSchema.value?.type
  return it === 'object' || (Array.isArray(it) && it.includes('object'))
})
const itemHasEnum = computed(
  () => Array.isArray(itemSchema.value?.enum) && (itemSchema.value?.enum?.length ?? 0) > 0
)

const arrayValue = computed<unknown[]>(() => (Array.isArray(props.modelValue) ? props.modelValue : []))

function isPropRequired(key: string): boolean {
  return !!props.schema?.required?.includes(key)
}

function setProp(key: string, val: unknown) {
  emitVal({ ...objValue.value, [key]: val })
}

// ---- map ----
function mapEntries(): Array<{ key: string; value: unknown }> {
  return Object.entries(objValue.value).map(([k, v]) => ({ key: k, value: v }))
}
function addMapKey() {
  emitVal({ ...objValue.value, ['']: '' })
}
function setMapValue(key: string, val: unknown) {
  emitVal({ ...objValue.value, [key]: val })
}
function setMapKey(oldKey: string, newKey: string) {
  const next: Record<string, unknown> = {}
  Object.entries(objValue.value).forEach(([k, v]) => {
    if (k === oldKey) next[newKey] = v
    else next[k] = v
  })
  emitVal(next)
}
function removeMapKey(key: string) {
  const next = { ...objValue.value }
  delete next[key]
  emitVal(next)
}

// ---- array ----
function addArrayItem() {
  const arr = [...arrayValue.value]
  if (itemIsObject.value) arr.push({})
  else if (itemSchema.value?.type === 'boolean') arr.push(false)
  else if (itemSchema.value?.type === 'number' || itemSchema.value?.type === 'integer') arr.push(0)
  else arr.push('')
  emitVal(arr)
}
function setArrayItem(idx: number, val: unknown) {
  const arr = [...arrayValue.value]
  arr[idx] = val
  emitVal(arr)
}
function removeArrayItem(idx: number) {
  const arr = [...arrayValue.value]
  arr.splice(idx, 1)
  emitVal(arr)
}
</script>

<template>
  <div class="schema-field">
    <!-- 标量 -->
    <el-form-item v-if="!isObject && !isArray" :label="fieldLabel" :required="required">
      <el-select
        v-if="hasEnum"
        :model-value="modelValue"
        clearable
        placeholder="请选择"
        @update:model-value="emitVal"
      >
        <el-option v-for="opt in schema.enum" :key="String(opt)" :label="String(opt)" :value="opt" />
      </el-select>
      <el-switch
        v-else-if="isBoolean"
        :model-value="!!modelValue"
        @update:model-value="emitVal"
      />
      <el-input-number
        v-else-if="isNumber"
        :model-value="modelValue === undefined || modelValue === null ? undefined : Number(modelValue)"
        :min="schema.minimum"
        :max="schema.maximum"
        controls-position="right"
        @update:model-value="emitVal"
      />
      <el-input
        v-else
        :model-value="modelValue === undefined || modelValue === null ? '' : String(modelValue)"
        :type="isSensitive ? 'password' : 'text'"
        :show-password="isSensitive"
        :placeholder="schema.description || ''"
        @update:model-value="emitVal"
      />
    </el-form-item>

    <!-- object with properties -->
    <template v-else-if="hasProperties">
      <el-form-item :label="fieldLabel">
        <div class="nested-group">
          <StageConfigField
            v-for="(sub, key) in schema.properties"
            :key="key"
            :schema="sub"
            :model-value="objValue[key]"
            :field-label="sub.title || String(key)"
            :required="isPropRequired(String(key))"
            @update:model-value="setProp(String(key), $event)"
          />
        </div>
      </el-form-item>
    </template>

    <!-- object map (additionalProperties) -->
    <template v-else-if="isMap">
      <el-form-item :label="fieldLabel" :required="required">
        <div class="map-editor">
          <div v-for="row in mapEntries()" :key="row.key" class="map-row">
            <el-input
              :model-value="row.key"
              placeholder="键"
              @update:model-value="setMapKey(row.key, $event)"
            />
            <el-input
              :model-value="row.value === undefined || row.value === null ? '' : String(row.value)"
              placeholder="值"
              @update:model-value="setMapValue(row.key, $event)"
            />
            <el-button link type="danger" @click="removeMapKey(row.key)">删除</el-button>
          </div>
          <el-button size="small" plain @click="addMapKey">新增键值</el-button>
        </div>
      </el-form-item>
    </template>

    <!-- array -->
    <template v-else-if="isArray">
      <el-form-item :label="fieldLabel" :required="required">
        <div class="array-editor">
          <div v-for="(item, idx) in arrayValue" :key="idx" class="array-row">
            <StageConfigField
              v-if="itemIsObject"
              :schema="itemSchema"
              :model-value="item"
              :field-label="`#${idx + 1}`"
              @update:model-value="setArrayItem(idx, $event)"
            />
            <el-select
              v-else-if="itemHasEnum"
              :model-value="item"
              clearable
              placeholder="请选择"
              @update:model-value="setArrayItem(idx, $event)"
            >
              <el-option
                v-for="opt in itemSchema?.enum"
                :key="String(opt)"
                :label="String(opt)"
                :value="opt"
              />
            </el-select>
            <el-input
              v-else
              :model-value="item === undefined || item === null ? '' : String(item)"
              placeholder="值"
              @update:model-value="setArrayItem(idx, $event)"
            />
            <el-button link type="danger" @click="removeArrayItem(idx)">删除</el-button>
          </div>
          <el-button size="small" plain @click="addArrayItem">新增项</el-button>
        </div>
      </el-form-item>
    </template>
  </div>
</template>

<style scoped>
.schema-field {
  width: 100%;
}
.nested-group {
  width: 100%;
  padding: 8px 12px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}
.map-row,
.array-row {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}
.map-editor,
.array-editor {
  width: 100%;
}
</style>
