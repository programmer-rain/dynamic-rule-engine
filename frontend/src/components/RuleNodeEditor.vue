<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { computed } from 'vue'
import draggable from 'vuedraggable'
import { ElMessage } from 'element-plus'
import { useEditorStore } from '@/stores/editor'
import type { FieldMeta, LogicOp, RuleNode } from '@/types/rule'
import ConditionEditor from './ConditionEditor.vue'

defineOptions({ name: 'RuleNodeEditor' })

const props = withDefaults(defineProps<{
  id: string
  metas: FieldMeta[]
  depth?: number
}>(), { depth: 0 })

const store = useEditorStore()
const node = computed(() => store.nodes[props.id])
const trace = computed(() => store.traces[props.id])
const children = computed({
  get: () => node.value?.type === 'GROUP' ? node.value.childIds : [],
  set: ids => store.reorder(props.id, ids),
})

function add(type: RuleNode['type']) {
  try {
    store.addChild(props.id, type)
  } catch (error) {
    ElMessage.warning((error as Error).message)
  }
}
</script>

<template>
  <div v-if="node" class="node-wrapper">
    <section
      v-if="node.type === 'GROUP'"
      class="group-node"
      :class="trace ? `trace-${trace.status.toLowerCase()}` : ''"
    >
      <header class="group-header">
        <span v-if="depth > 0" class="drag-handle" title="拖拽排序">排序</span>
        <el-select
          :model-value="node.op"
          class="logic-select"
          @update:model-value="store.changeLogic(id, $event as LogicOp)"
        >
          <el-option label="全部满足 AND" value="AND" />
          <el-option label="任一满足 OR" value="OR" />
          <el-option label="取反 NOT" value="NOT" />
        </el-select>
        <span class="group-caption">{{ node.op === 'NOT' ? '否定唯一子条件' : '组内条件按此逻辑连接' }}</span>
        <div class="group-actions">
          <button class="text-button" @click="add('CONDITION')">+ 条件</button>
          <button
            v-if="depth < 5 && !(node.op === 'NOT' && node.childIds.length)"
            class="text-button"
            @click="add('GROUP')"
          >+ 分组</button>
          <button
            v-if="!(node.op === 'NOT' && node.childIds.length)"
            class="text-button"
            @click="add('EXPR')"
          >+ 表达式</button>
          <button v-if="depth > 0" class="text-button danger" @click="store.remove(id)">删除组</button>
        </div>
      </header>

      <div v-if="!node.childIds.length" class="empty-group">
        空分组尚未配置条件，请从上方添加。
      </div>
      <draggable
        v-else
        v-model="children"
        item-key="id"
        handle=".drag-handle"
        :animation="160"
        class="group-children"
      >
        <template #item="{ element }">
          <RuleNodeEditor :id="element" :metas="metas" :depth="depth + 1" />
        </template>
      </draggable>
    </section>

    <div v-else-if="node.type === 'CONDITION'" class="leaf-row">
      <span class="drag-handle" title="拖拽排序">排序</span>
      <ConditionEditor :id="id" :metas="metas" />
    </div>

    <section v-else class="expression-node" :class="trace ? `trace-${trace.status.toLowerCase()}` : ''">
      <div class="expression-header">
        <span class="drag-handle">排序</span>
        <strong>受限表达式</strong>
        <span>Aviator 沙箱</span>
        <button class="text-button danger" @click="store.remove(id)">删除</button>
      </div>
      <el-input
        :model-value="node.expr"
        type="textarea"
        :rows="2"
        spellcheck="false"
        @update:model-value="store.patch(id, { expr: String($event) })"
      />
      <p>仅允许白名单函数；变量使用 facts 中的平铺 key，例如 amount、city。</p>
      <div v-if="trace" class="trace-detail">执行状态：{{ trace.status }}</div>
    </section>
  </div>
</template>
