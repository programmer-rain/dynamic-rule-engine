/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
import { defineStore } from 'pinia'
import { toRaw } from 'vue'
import type {
  CondOp,
  ConditionNode,
  EditorGroup,
  EditorNode,
  ExprNode,
  FieldMeta,
  GroupNode,
  LogicOp,
  RuleNode,
  TraceEntry,
} from '@/types/rule'

export const uid = () => `n-${crypto.randomUUID()}`

export function defaultValueOf(op: CondOp): unknown {
  if (op === 'IS_NULL') return null
  if (op === 'IN' || op === 'NOT_IN') return []
  if (op === 'BETWEEN') return [0, 100]
  if (['GT', 'GTE', 'LT', 'LTE'].includes(op)) return 0
  if (['CONTAINS', 'NOT_CONTAINS', 'MATCHES', 'REGEX'].includes(op)) return ''
  return ''
}

function condition(id = uid()): ConditionNode {
  return { id, type: 'CONDITION', field: 'order.amount', op: 'GTE', value: 200 }
}

export function blankRoot(): GroupNode {
  return { id: uid(), type: 'GROUP', op: 'AND', children: [condition()] }
}

export const useEditorStore = defineStore('editor', {
  state: () => ({
    rootId: '',
    nodes: {} as Record<string, EditorNode>,
    history: [] as string[],
    traces: {} as Record<string, TraceEntry>,
    dirty: false,
  }),

  getters: {
    group: (state) => (id: string) => state.nodes[id] as EditorGroup,
    condition: (state) => (id: string) => state.nodes[id] as ConditionNode,
    expression: (state) => (id: string) => state.nodes[id] as ExprNode,
  },

  actions: {
    load(root: GroupNode) {
      this.rootId = root.id
      this.nodes = {}
      this.history = []
      this.traces = {}
      this.normalize(root)
      this.dirty = false
    },

    normalize(node: RuleNode) {
      if (node.type === 'GROUP') {
        this.nodes[node.id] = {
          id: node.id,
          type: 'GROUP',
          op: node.op,
          childIds: node.children.map(child => child.id),
        }
        node.children.forEach(child => this.normalize(child))
      } else {
        // toRaw 脱掉 Vue 响应式 Proxy：structuredClone 无法克隆 Proxy，会抛 DataCloneError
        this.nodes[node.id] = structuredClone(toRaw(node))
      }
    },

    snapshot() {
      return JSON.stringify({ rootId: this.rootId, nodes: this.nodes })
    },

    checkpoint() {
      this.history.push(this.snapshot())
      if (this.history.length > 30) this.history.shift()
      this.dirty = true
    },

    undo() {
      const previous = this.history.pop()
      if (!previous) return
      const state = JSON.parse(previous)
      this.rootId = state.rootId
      this.nodes = state.nodes
      this.traces = {}
      this.dirty = true
    },

    patch(id: string, updates: Partial<EditorNode>) {
      const old = this.nodes[id]
      if (!old) return
      this.checkpoint()
      this.nodes[id] = { ...old, ...updates } as EditorNode
    },

    changeLogic(id: string, op: LogicOp) {
      const group = this.group(id)
      if (op === 'NOT' && group.childIds.length > 1) {
        group.childIds.slice(1).forEach(childId => this.remove(childId, false))
      }
      this.patch(id, { op })
    },

    changeField(id: string, field: string, meta?: FieldMeta) {
      const op = meta?.ops[0] || 'EQ'
      let value = defaultValueOf(op)
      if (meta?.dataType === 'BOOL' && (op === 'EQ' || op === 'NE')) value = true
      if (meta?.dataType === 'NUMBER' && (op === 'EQ' || op === 'NE')) value = 0
      this.patch(id, { field, op, value })
    },

    changeOp(id: string, op: CondOp) {
      this.patch(id, { op, value: defaultValueOf(op) })
    },

    addChild(parentId: string, type: RuleNode['type']): string {
      const parent = this.group(parentId)
      if (!parent || parent.type !== 'GROUP') throw new Error('只能在分组中添加节点')
      if (parent.op === 'NOT' && parent.childIds.length >= 1) {
        throw new Error('NOT 分组只能包含一个子节点')
      }

      this.checkpoint()
      let node: EditorNode
      if (type === 'GROUP') {
        node = { id: uid(), type: 'GROUP', op: 'AND', childIds: [] }
      } else if (type === 'EXPR') {
        node = { id: uid(), type: 'EXPR', expr: 'math.max(amount, 0) >= 100' }
      } else {
        node = condition()
      }
      this.nodes[node.id] = node
      parent.childIds = [...parent.childIds, node.id]
      this.nodes[parentId] = { ...parent }
      return node.id
    },

    remove(id: string, recordHistory = true) {
      if (id === this.rootId) return
      const node = this.nodes[id]
      if (!node) return
      if (recordHistory) this.checkpoint()
      if (node.type === 'GROUP') [...node.childIds].forEach(childId => this.remove(childId, false))

      Object.values(this.nodes).forEach(parent => {
        if (parent.type === 'GROUP' && parent.childIds.includes(id)) {
          parent.childIds = parent.childIds.filter(childId => childId !== id)
          this.nodes[parent.id] = { ...parent }
        }
      })
      delete this.nodes[id]
      delete this.traces[id]
      this.dirty = true
    },

    reorder(parentId: string, childIds: string[]) {
      const group = this.group(parentId)
      if (group.childIds.join(',') === childIds.join(',')) return
      this.patch(parentId, { childIds })
    },

    setTraces(traces: Record<string, TraceEntry>) {
      this.traces = traces
    },

    toDsl(id?: string): RuleNode {
      const node = this.nodes[id ?? this.rootId]
      if (!node) throw new Error('规则树为空')
      if (node.type !== 'GROUP') return structuredClone(toRaw(node))
      return {
        id: node.id,
        type: 'GROUP',
        op: node.op,
        children: node.childIds.map(childId => this.toDsl(childId)),
      }
    },

    validate(): string | null {
      const walk = (id: string, depth: number): string | null => {
        if (depth > 5) return '规则嵌套不能超过 5 层'
        const node = this.nodes[id]
        if (!node) return '存在已失效的节点，请撤销或刷新'
        if (node.type === 'EXPR') return node.expr.trim() ? null : '表达式不能为空'
        if (node.type === 'CONDITION') {
          if (!node.field || !node.op) return '存在未完整的条件'
          if (node.op === 'IS_NULL') return null
          if (node.value === '' || node.value === undefined || node.value === null) return '存在未填写的比较值'
          if (Array.isArray(node.value) && node.value.length === 0) return '多值条件不能为空'
          return null
        }
        if (!node.childIds.length) return '空分组不能发布，请添加条件'
        if (node.op === 'NOT' && node.childIds.length !== 1) return 'NOT 分组只能有一个子节点'
        for (const childId of node.childIds) {
          const error = walk(childId, depth + 1)
          if (error) return error
        }
        return null
      }
      return this.rootId ? walk(this.rootId, 0) : '规则树为空'
    },
  },
})
