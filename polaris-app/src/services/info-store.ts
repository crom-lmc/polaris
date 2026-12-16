/**
 * 信息类详情（工资条 / 通讯录 / 资产）从列表跳转到全屏页时，用 id 暂存明细。
 * URL 只传 id，避免把明细对象塞进查询串。
 * 纯内存：App 进程内有效，取不到时详情页提示返回列表重新打开。
 */
export interface InfoDetail {
  id: string
  title: string
  rows: Array<{ label: string; value: string }>
}

const details = new Map<string, InfoDetail>()

export function putInfoDetail(detail: InfoDetail): void {
  details.set(detail.id, detail)
}

export function getInfoDetail(id: string): InfoDetail | undefined {
  return details.get(id)
}
