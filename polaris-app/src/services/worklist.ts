/**
 * 消息 / 待办演示数据服务（本期无真实业务接口）。
 * 统一返回分页结构，签名与后续真实 API 一致——接入真实接口时只需替换
 * fetchWorkList 内部实现，页面与 usePagedList 无需改动。
 * 数据为本地确定性生成，不依赖 Date / URL / 随机 Web API，App 端可稳定运行。
 */
import type { PageData, PageParams } from '@/shared/use-paged-list'

export type WorkKind = 'message' | 'todo' | 'approval'

export interface WorkItem {
  id: string
  kind: WorkKind
  category: string
  categoryName: string
  title: string
  summary: string
  time: string
  status: string
  unread: boolean
}

export interface WorkFilter {
  value: string
  label: string
}

/** 消息/待办共用同一套类型过滤项，两个 tab 都能按全部类型筛选。 */
const workTypeFilters: WorkFilter[] = [
  { value: '', label: '全部' },
  { value: 'system', label: '系统通知' },
  { value: 'approval', label: '审批结果' },
  { value: 'remind', label: '提醒' },
  { value: 'leave', label: '请假' },
  { value: 'overtime', label: '加班' },
  { value: 'expense', label: '报销' },
  { value: 'other', label: '其他' },
]

export const workFilters: Record<WorkKind, WorkFilter[]> = {
  message: workTypeFilters,
  todo: workTypeFilters,
  approval: [
    { value: '', label: '全部' },
    { value: 'pending', label: '待我审批' },
    { value: 'done', label: '已处理' },
    { value: 'mine', label: '我发起的' },
  ],
}

const categoryNames: Record<string, string> = {
  system: '系统通知',
  approval: '审批结果',
  remind: '提醒',
  leave: '请假',
  overtime: '加班',
  expense: '报销',
  other: '其他',
  pending: '待我审批',
  done: '已处理',
  mine: '我发起的',
}

/** 固定种子内容，确定性生成，避免每次调用结果漂移。 */
const templates: Record<WorkKind, Array<{ category: string; title: string; summary: string; status: string }>> = {
  message: [
    { category: 'system', title: '账号登录提醒', summary: '您的账号在移动端完成登录，如非本人操作请及时修改密码。', status: '已读' },
    { category: 'approval', title: '请假申请已通过', summary: '您提交的请假申请已通过部门负责人审批。', status: '已处理' },
    { category: 'remind', title: '待处理事项提醒', summary: '您有新的待办事项需要处理，请及时查看。', status: '待查看' },
    { category: 'system', title: '系统升级通知', summary: '北极星系统将于本周日 22:00-23:00 进行例行维护。', status: '已读' },
    { category: 'approval', title: '报销单已驳回', summary: '您提交的报销单因发票信息不完整被驳回，请补充后重新提交。', status: '已处理' },
    { category: 'leave', title: '年假余额提醒', summary: '您本年度剩余年假 5 天，请合理安排休假。', status: '已读' },
    { category: 'overtime', title: '加班确认通知', summary: '上周末加班 6 小时已确认，已计入考勤记录。', status: '已读' },
    { category: 'expense', title: '报销到账通知', summary: '差旅报销 2,860.00 元已到账，请查收。', status: '已处理' },
    { category: 'other', title: '会议室预定成功', summary: 'A301 会议室已为您预定，请按时参加。', status: '已读' },
  ],
  todo: [
    { category: 'leave', title: '年假申请待审批', summary: '员工提交 3 天年假申请，请查看并审批。', status: '待处理' },
    { category: 'overtime', title: '加班申请待确认', summary: '员工提交周末加班申请，请确认加班时长。', status: '待处理' },
    { category: 'expense', title: '差旅报销待审核', summary: '员工提交差旅报销单，金额 2,860.00 元，请审核。', status: '待处理' },
    { category: 'other', title: '会议室预定待确认', summary: '员工预定 A301 会议室，请确认是否冲突。', status: '待处理' },
    { category: 'leave', title: '病假申请待审批', summary: '员工提交 1 天病假申请，请查看并审批。', status: '待处理' },
    { category: 'system', title: '账号信息待完善', summary: '员工账号缺少紧急联系人信息，请通知补充。', status: '待处理' },
    { category: 'approval', title: '调岗审批待处理', summary: '员工提交调岗申请，请核实用人部门意见。', status: '待处理' },
    { category: 'remind', title: '试用期转正提醒', summary: '3 名员工试用期即将届满，请安排转正评估。', status: '待处理' },
  ],
  approval: [
    { category: 'pending', title: '请假审批 · 张伟', summary: '年假 3 天，2026-11-28 至 2026-11-30，等待您审批。', status: '待审批' },
    { category: 'done', title: '报销审批 · 李娜', summary: '差旅报销 2,860.00 元，您已于昨日通过。', status: '已通过' },
    { category: 'mine', title: '我发起的加班申请', summary: '周末加班申请，已提交部门负责人审批。', status: '审批中' },
    { category: 'pending', title: '会议室审批 · 王强', summary: 'A301 会议室预定申请，请确认时段。', status: '待审批' },
    { category: 'done', title: '采购审批 · 赵敏', summary: '办公用品采购申请，您已驳回。', status: '已驳回' },
  ],
}

function buildDataset(kind: WorkKind): WorkItem[] {
  const rows: WorkItem[] = []
  const list = templates[kind]
  const count = 26 // 两页以上，便于验证加载更多
  for (let i = 0; i < count; i++) {
    const t = list[i % list.length]
    const day = String(28 - Math.floor(i / 2)).padStart(2, '0')
    const hour = String(9 + (i % 9)).padStart(2, '0')
    rows.push({
      id: `${kind}-${String(i + 1).padStart(3, '0')}`,
      kind,
      category: t.category,
      categoryName: categoryNames[t.category] || '其他',
      title: t.title,
      summary: t.summary,
      time: `2026-11-${day} ${hour}:20`,
      status: t.status,
      unread: i % 3 === 0,
    })
  }
  return rows
}

const datasets: Record<WorkKind, WorkItem[]> = {
  message: buildDataset('message'),
  todo: buildDataset('todo'),
  approval: buildDataset('approval'),
}

/** 统一分页查询：类型过滤 + 关键字（标题/摘要）匹配 + 分页。 */
export async function fetchWorkList(kind: WorkKind, params: PageParams): Promise<PageData<WorkItem>> {
  let rows = datasets[kind]
  if (params.type) rows = rows.filter((r) => r.category === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) {
    rows = rows.filter(
      (r) => r.title.toLowerCase().indexOf(kw) >= 0 || r.summary.toLowerCase().indexOf(kw) >= 0,
    )
  }
  const start = (params.page - 1) * params.size
  return { list: rows.slice(start, start + params.size), total: rows.length }
}
