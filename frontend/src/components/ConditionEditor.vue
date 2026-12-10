<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { computed } from 'vue'
import { useEditorStore } from '@/stores/editor'
import type { CondOp, FieldMeta } from '@/types/rule'
import ValueEditor from './ValueEditor.vue'

const props = defineProps<{ id: string; metas: FieldMeta[] }>()
const store = useEditorStore()
const node = computed(() => store.condition(props.id))
const meta = computed(() => props.metas.find(item => item.key === node.value?.field))
const trace = computed(() => store.traces[props.id])
const allowedOps = computed(() => meta.value?.ops || [])

function format(value: unknown) {
  if (value === undefined) return '—'
  return typeof value === 'string' ? value : JSON.stringify(value)
}
</script>

<template>
  <div v-if="node" class="condition-editor" :class="trace ? `trace-${trace.status.toLowerCase()}` : ''">
    <div class="condition-grid">
      <el-select
        :model-value="node.field"
        filterable
        placeholder="选择字段"
        @update:model-value="store.changeField(id, String($event), metas.find(m => m.key === $event))"
      >
        <el-option
          v-for="field in metas"
          :key="field.key"
          :label="field.label"
          :value="field.key"
        >
          <span>{{ field.label }}</span>
          <small class="option-code">{{ field.key }}</small>
        </el-option>
      </el-select>

      <el-select
        :model-value="node.op"
        placeholder="操作符"
        @update:model-value="store.changeOp(id, $event as CondOp)"
      >
        <el-option v-for="op in allowedOps" :key="op" :label="op" :value="op" />
      </el-select>

      <ValueEditor
        :meta="meta"
        :op="node.op"
        :model-value="node.value"
        @update:model-value="store.patch(id, { value: $event })"
      />

      <button class="text-button danger" title="删除条件" @click="store.remove(id)">删除</button>
    </div>
    <div v-if="trace" class="trace-detail">
      <span>{{ trace.status === 'TRUE' ? '条件成立' : trace.status === 'FALSE' ? '条件不成立' : '短路未执行' }}</span>
      <span v-if="trace.status !== 'SKIPPED'">实际值：{{ format(trace.actual) }}；期望值：{{ format(trace.expected) }}</span>
    </div>
  </div>
</template>
