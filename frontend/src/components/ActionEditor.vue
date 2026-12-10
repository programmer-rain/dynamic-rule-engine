<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { ElMessage } from 'element-plus'
import type { ActionDef } from '@/types/rule'

const props = defineProps<{ actions: ActionDef[] }>()
const emit = defineEmits<{ 'update:actions': [actions: ActionDef[]] }>()
const types = ['COUPON', 'REWARD', 'DISCOUNT', 'TAG', 'FILTER', 'PASS', 'REJECT', 'BLOCK', 'MANUAL']

function update(index: number, patch: Partial<ActionDef>) {
  const next = props.actions.map((action, i) => i === index ? { ...action, ...patch } : action)
  emit('update:actions', next)
}

function updateParams(index: number, text: string) {
  try {
    const params = JSON.parse(text || '{}')
    if (typeof params !== 'object' || Array.isArray(params) || params === null) throw new Error()
    update(index, { params })
  } catch {
    ElMessage.error('动作参数必须是合法 JSON 对象')
  }
}

function add() {
  emit('update:actions', [...props.actions, { type: 'TAG', params: { simulated: true } }])
}

function remove(index: number) {
  emit('update:actions', props.actions.filter((_, i) => i !== index))
}
</script>

<template>
  <section class="action-section">
    <div class="section-heading">
      <div>
        <span class="eyebrow">ACTION</span>
        <h3>命中后做什么</h3>
      </div>
      <button class="text-button" @click="add">+ 添加动作</button>
    </div>
    <p class="section-tip">Demo 仅返回模拟动作，不发券、不发 MQ、不调用外部业务。</p>
    <div v-for="(action, index) in actions" :key="index" class="action-row">
      <el-select :model-value="action.type" @update:model-value="update(index, { type: String($event) })">
        <el-option v-for="type in types" :key="type" :label="type" :value="type" />
      </el-select>
      <el-input
        :model-value="JSON.stringify(action.params)"
        placeholder='{"templateId":"T20"}'
        @change="updateParams(index, String($event))"
      />
      <button class="text-button danger" @click="remove(index)">删除</button>
    </div>
    <div v-if="!actions.length" class="empty-actions">尚未配置动作，保存前至少添加一个。</div>
  </section>
</template>
