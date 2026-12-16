/**
 * 列表跳转到详情/编辑页时，用 id 暂存记录。
 * URL 只传 id（雪花 ID 用字符串），避免中文/长文本/大对象塞进查询串。
 * 纯内存：App 进程内有效，冷启动或页面重建后取不到时详情页降级提示返回列表。
 */
import type { FeatureRecord } from './demo-features'

const records = new Map<string, FeatureRecord>()

/** 列表点击时存入（含 featureCode，详情页据此组装字段与操作） */
export function putRecord(record: FeatureRecord, featureCode: string): void {
  records.set(record.id, { ...record, featureCode })
}

export function getRecord(id: string): (FeatureRecord & { featureCode?: string }) | undefined {
  return records.get(id)
}

export function removeRecord(id: string): void {
  records.delete(id)
}
