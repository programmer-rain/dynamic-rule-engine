<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { CondOp, FieldMeta } from '@/types/rule'

const props = defineProps<{
  meta?: FieldMeta
  op: CondOp
  modelValue: unknown
}>()
const emit = defineEmits<{ 'update:modelValue': [value: unknown] }>()

const remoteLoading = ref(false)
const remoteOptions = ref<string[]>(['device-bj-001', 'device-sh-002', 'device-gz-003'])
let remoteTimer: ReturnType<typeof setTimeout> | undefined

const isMulti = computed(() => props.op === 'IN' || props.op === 'NOT_IN')
const multiValue = computed(() => Array.isArray(props.modelValue) ? props.modelValue : [])
const rangeValue = computed(() => Array.isArray(props.modelValue) ? props.modelValue : [0, 100])
const showNumber = computed(() => props.meta?.dataType === 'NUMBER' && !isMulti.value && props.op !== 'BETWEEN')

function updateRange(index: number, value: number) {
  const next = [...rangeValue.value]
  next[index] = value
  emit('update:modelValue', next)
}

function searchRemote(keyword: string) {
  clearTimeout(remoteTimer)
  remoteLoading.value = true
  remoteTimer = setTimeout(() => {
    const all = ['device-bj-001', 'device-sh-002', 'device-gz-003', 'device-sz-004']
    remoteOptions.value = all.filter(item => item.includes(keyword))
    remoteLoading.value = false
  }, 300)
}
</script>

<template>
  <span v-if="op === 'IS_NULL'" class="null-label">无需填值</span>

  <div v-else-if="op === 'BETWEEN'" class="range-editor">
    <el-input-number
      :model-value="Number(rangeValue[0])"
      :controls="false"
      @update:model-value="updateRange(0, Number($event))"
    />
    <span>至</span>
    <el-input-number
      :model-value="Number(rangeValue[1])"
      :controls="false"
      @update:model-value="updateRange(1, Number($event))"
    />
  </div>

  <el-select
    v-else-if="isMulti"
    :model-value="multiValue"
    multiple
    filterable
    allow-create
    default-first-option
    placeholder="输入或选择多个值"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-option
      v-for="option in meta?.options || []"
      :key="String(option.value)"
      :label="option.label"
      :value="option.value"
    />
  </el-select>

  <el-switch
    v-else-if="meta?.dataType === 'BOOL'"
    :model-value="Boolean(modelValue)"
    inline-prompt
    active-text="是"
    inactive-text="否"
    @update:model-value="emit('update:modelValue', $event)"
  />

  <el-input-number
    v-else-if="showNumber"
    :model-value="Number(modelValue || 0)"
    :controls="false"
    @update:model-value="emit('update:modelValue', $event)"
  />

  <el-select
    v-else-if="meta?.widget === 'select'"
    :model-value="modelValue"
    filterable
    placeholder="请选择"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-option
      v-for="option in meta.options || []"
      :key="String(option.value)"
      :label="option.label"
      :value="option.value"
    />
  </el-select>

  <el-date-picker
    v-else-if="meta?.dataType === 'DATE'"
    :model-value="modelValue"
    type="date"
    value-format="YYYY-MM-DD"
    placeholder="选择日期"
    @update:model-value="emit('update:modelValue', $event)"
  />

  <el-select
    v-else-if="meta?.widget === 'remoteSelect'"
    :model-value="modelValue"
    filterable
    remote
    :remote-method="searchRemote"
    :loading="remoteLoading"
    placeholder="远程搜索设备"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-option v-for="item in remoteOptions" :key="item" :label="item" :value="item" />
  </el-select>

  <el-input
    v-else
    :model-value="modelValue"
    :placeholder="op === 'REGEX' || op === 'MATCHES' ? '例如 B.*' : '请输入比较值'"
    @update:model-value="emit('update:modelValue', $event)"
  />
</template>
