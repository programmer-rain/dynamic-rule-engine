/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
import type { EngineResult, ExecutionLog, FieldMeta, GroupNode, RuleDto, VersionSnapshot } from '@/types/rule'

async function request<T>(url: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(url, {
    ...options,
    headers: { 'Content-Type': 'application/json', ...options.headers },
  })
  if (response.status === 204) return undefined as T
  const body = await response.json().catch(() => ({}))
  if (!response.ok) throw new Error(body.message || `请求失败 (${response.status})`)
  return body as T
}

const json = (method: string, data?: unknown): RequestInit => ({
  method,
  body: data === undefined ? undefined : JSON.stringify(data),
})

export const ruleApi = {
  meta: (scene = 'MARKETING') => request<FieldMeta[]>(`/api/meta?scene=${scene}`),
  list: () => request<RuleDto[]>('/api/rules'),
  get: (id: number) => request<RuleDto>(`/api/rules/${id}`),
  save: (rule: RuleDto) => request<RuleDto>('/api/rules', json('POST', rule)),
  remove: (id: number) => request<void>(`/api/rules/${id}`, json('DELETE')),
  publish: (id: number, expectedVersion: number, grayRatio: number) =>
    request<RuleDto>(`/api/rules/${id}/publish`, json('POST', { expectedVersion, grayRatio, operator: 'demo-ui' })),
  rollback: (id: number, version: number) =>
    request<RuleDto>(`/api/rules/${id}/rollback/${version}`, json('POST', { operator: 'demo-ui' })),
  versions: (id: number) => request<VersionSnapshot[]>(`/api/rules/${id}/versions`),
  dryRun: (root: GroupNode, facts: Record<string, unknown>, signal?: AbortSignal) =>
    request<EngineResult>('/api/rules/dry-run', { ...json('POST', { root, facts }), signal }),
  execute: (sceneCode: string, bizNo: string, userId: number, facts: Record<string, unknown>) =>
    request<EngineResult>('/api/rules/execute', json('POST', { sceneCode, bizNo, userId, facts })),
  traces: () => request<ExecutionLog[]>('/api/traces?limit=8'),
}
