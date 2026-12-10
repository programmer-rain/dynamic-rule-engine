/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
export type LogicOp = 'AND' | 'OR' | 'NOT'

export interface OpValueMap {
  EQ: string | number | boolean
  NE: string | number | boolean
  GT: number
  GTE: number
  LT: number
  LTE: number
  BETWEEN: [number, number]
  IN: Array<string | number>
  NOT_IN: Array<string | number>
  CONTAINS: string
  NOT_CONTAINS: string
  MATCHES: string
  REGEX: string
  IS_NULL: null
}

export type CondOp = keyof OpValueMap

export interface ConditionNode {
  id: string
  type: 'CONDITION'
  field: string
  op: CondOp
  value: unknown
}

export interface GroupNode {
  id: string
  type: 'GROUP'
  op: LogicOp
  children: RuleNode[]
}

export interface ExprNode {
  id: string
  type: 'EXPR'
  expr: string
}

export type RuleNode = GroupNode | ConditionNode | ExprNode

export interface EditorGroup {
  id: string
  type: 'GROUP'
  op: LogicOp
  childIds: string[]
}

export type EditorNode = EditorGroup | ConditionNode | ExprNode

export interface FieldMeta {
  key: string
  label: string
  dataType: 'NUMBER' | 'STRING' | 'ENUM' | 'DATE' | 'BOOL'
  ops: CondOp[]
  widget: 'number' | 'input' | 'select' | 'date' | 'boolean' | 'tags' | 'range' | 'remoteSelect'
  options?: Array<{ label: string; value: string | number }>
  cost: number
}

export interface ActionDef {
  type: string
  params: Record<string, unknown>
}

export interface RuleDto {
  id: number | null
  ruleCode: string
  ruleName: string
  sceneCode: string
  description: string
  priority: number
  terminateOnHit: boolean
  status: 'DRAFT' | 'PUBLISHED' | 'OFFLINE'
  version: number
  root: GroupNode
  actions: ActionDef[]
  grayRatio: number
  stableVersion: number | null
  publishedVersion: number | null
  updatedBy: string
  updateTime: string | null
}

export interface TraceEntry {
  status: 'TRUE' | 'FALSE' | 'SKIPPED'
  actual?: unknown
  expected?: unknown
}

export interface EngineResult {
  hit: boolean
  bizNo: string
  releaseVersion?: number
  actions: Array<{ type: string; ruleCode: string; params: Record<string, unknown> }>
  hits: Array<{
    ruleCode: string
    ruleName: string
    version: number
    matched: boolean
    trace: Record<string, TraceEntry>
    costMs: number
    error?: string
  }>
  traces: Record<string, TraceEntry>
  costMs: number
  message: string
}

export interface VersionSnapshot {
  id: number
  ruleId: number
  version: number
  root: GroupNode
  actions: ActionDef[]
  publishedBy: string
  publishedTime: string
}

export interface ExecutionLog {
  id: number
  bizNo: string
  sceneCode: string
  hit: boolean
  costMs: number
  result: EngineResult
  createdAt: string
}
