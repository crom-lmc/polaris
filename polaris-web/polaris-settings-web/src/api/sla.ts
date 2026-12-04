import request from './request'

/** 服务台 SLA 阈值：GLOBAL 全局默认（必填，禁删禁停用） / CATEGORY 分类 / ITEM 事项 */
export interface SlaThreshold {
  id: string
  scope: 'GLOBAL' | 'CATEGORY' | 'ITEM'
  targetCode: string
  targetName: string
  slaHours: number
  enabled: number
  builtIn: number
  sort: number
}

export type SlaThresholdPayload = Pick<
  SlaThreshold,
  'scope' | 'targetCode' | 'targetName' | 'slaHours' | 'enabled' | 'sort'
>

export function listSlaThresholds(keyword?: string) {
  return request.get<never, SlaThreshold[]>('/api/settings/sla/thresholds', { params: { keyword } })
}

export function createSlaThreshold(payload: SlaThresholdPayload) {
  return request.post<never, SlaThreshold>('/api/settings/sla/thresholds', payload)
}

export function updateSlaThreshold(id: string, payload: SlaThresholdPayload) {
  return request.patch<never, SlaThreshold>(`/api/settings/sla/thresholds/${id}`, payload)
}

export function updateSlaThresholdEnabled(id: string, enabled: number) {
  return request.patch<never, SlaThreshold>(`/api/settings/sla/thresholds/${id}/enabled`, { enabled })
}

export function deleteSlaThreshold(id: string) {
  return request.delete<never, void>(`/api/settings/sla/thresholds/${id}`)
}
