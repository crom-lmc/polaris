<template>
  <div class="page-container delegate-page ft-page">
    <div class="page-root">
      <section class="panel ft-grow">
      <div class="panel-head ft-head">
        <span>
          转签配置
          <span class="muted head-sub">委托人在指定时间段内把审批权转给被委托人 · 优先级 具体类型 &gt; 应用 &gt; 全局</span>
        </span>
        <a-space :size="8">
          <a-button @click="load">刷新</a-button>
          <a-button v-if="canManage" type="primary" @click="openCreate">{{ store.permName('approval:delegate:manage', '新增转签') }}</a-button>
        </a-space>
      </div>

      <div class="filter-bar">
        <span class="filter-label">状态</span>
        <a-select v-model:value="filterStatus" style="width: 130px" placeholder="全部状态">
          <a-select-option value="ALL">全部</a-select-option>
          <a-select-option value="ACTIVE">生效中</a-select-option>
          <a-select-option value="UPCOMING">未开始</a-select-option>
          <a-select-option value="EXPIRED">已过期</a-select-option>
          <a-select-option value="DISABLED">停用</a-select-option>
        </a-select>
        <span class="filter-label">委托人</span>
        <a-select v-model:value="filterOwner" style="width: 160px" placeholder="全部委托人" show-search option-filter-prop="label" allow-clear>
          <a-select-option v-for="o in ownerOptions" :key="o.id" :value="o.id" :label="o.name">{{ o.name }}</a-select-option>
        </a-select>
        <span class="filter-tip">正在生效的排在最前</span>
      </div>

      <div class="panel-body table-body ft-table" v-top-scrollbar
           :class="{ 'empty-fill': !loading && !filteredRows.length }" style="--ft-min-width: 1300px">
        <template v-if="!loading && !filteredRows.length">
          <div class="tbl-empty-fill">
            <div class="tbl-empty-head">
              <div v-for="c in columns" :key="c.key" class="tbl-empty-head-cell"
                   :style="c.width ? { flex: `0 0 ${c.width}px` } : { flex: '1 1 0' }">{{ c.title }}</div>
            </div>
            <div class="tbl-empty-body"><a-empty description="暂无转签配置" /></div>
          </div>
        </template>
        <a-table v-else :columns="columns" :data-source="filteredRows" :loading="loading" row-key="id" size="small"
                 :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'owner'">{{ record.ownerName || record.ownerId }}</template>
            <template v-else-if="column.key === 'delegate'">{{ record.delegateName || record.delegateId }}</template>
            <template v-else-if="column.key === 'scope'">
              <a-tag v-if="record.bizType && record.appCode" color="blue">{{ appNameOf(record.appCode) }} · {{ bizNameOf(record.bizType) }}</a-tag>
              <a-tag v-else-if="record.bizType" color="blue">{{ bizNameOf(record.bizType) }}</a-tag>
              <a-tag v-else-if="record.appCode" color="purple">{{ appNameOf(record.appCode) }}</a-tag>
              <a-tag v-else>全局</a-tag>
            </template>
            <template v-else-if="column.key === 'period'">{{ fmtTime(record.startTime) }} ~ {{ fmtTime(record.endTime) }}</template>
            <template v-else-if="column.key === 'enabled'">
              <a-tag :color="statusColorOf(record)">{{ statusLabelOf(record) }}</a-tag>
            </template>
            <template v-else-if="column.key === 'action'">
              <a-space v-if="canManage" :size="10">
                <a @click="openEdit(record)">编辑</a>
                <a-popconfirm title="确认删除该转签配置？" @confirm="remove(record)">
                  <a class="danger-link">删除</a>
                </a-popconfirm>
              </a-space>
            </template>
          </template>
        </a-table>
      </div>
      </section>
    </div>

    <!-- 编辑弹窗 -->
    <a-modal v-model:open="dialogOpen" :title="editingId ? '编辑转签' : '新增转签'" :width="620" centered
             :confirm-loading="saving" @ok="save" :ok-text="store.permName('approval:delegate:manage', '保存')">
      <a-form :label-col="{ span: 5 }" :wrapper-col="{ span: 19 }" style="margin-top: 16px">
        <a-form-item label="委托人" required>
          <a-space>
            <a-input :value="form.ownerName || form.ownerId" readonly placeholder="点击选择" style="width: 240px" />
            <a-button @click="openPicker('owner')">选择</a-button>
          </a-space>
        </a-form-item>
        <a-form-item label="被委托人" required>
          <a-space>
            <a-input :value="form.delegateName || form.delegateId" readonly placeholder="点击选择" style="width: 240px" />
            <a-button @click="openPicker('delegate')">选择</a-button>
          </a-space>
        </a-form-item>
        <a-form-item label="归属应用">
          <a-select v-model:value="form.appCode" show-search option-filter-prop="label" allow-clear
                    style="width: 100%" placeholder="不限（全局）" @change="onAppChange">
            <a-select-option v-for="a in apps" :key="a.code" :value="a.code" :label="a.name">{{ a.name }}</a-select-option>
          </a-select>
          <div class="field-hint">优先级：具体审批类型 &gt; 应用 &gt; 全局；同维度同一时间段只能有一笔</div>
        </a-form-item>
        <a-form-item label="审批类型">
          <a-select v-model:value="form.bizType" show-search option-filter-prop="label" allow-clear
                    style="width: 100%" placeholder="不限（该应用下全部类型）">
            <a-select-option v-for="b in bizTypeOptions" :key="b.bizType" :value="b.bizType" :label="b.bizName">
              {{ b.bizName }}（{{ b.bizType }}）
            </a-select-option>
          </a-select>
          <div v-if="!form.appCode" class="field-hint">先选应用后再选审批类型，类型随应用过滤</div>
        </a-form-item>
        <a-form-item label="生效时间" required>
          <a-range-picker v-model:value="period" show-time style="width: 100%" format="YYYY-MM-DD HH:mm:ss" />
        </a-form-item>
        <a-form-item label="备注">
          <a-input v-model:value="form.remark" placeholder="可选" />
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 选人弹窗：组织树 + 成员 -->
    <a-modal v-model:open="pickerOpen" :title="pickerTarget === 'owner' ? '选择委托人' : '选择被委托人'" :width="720" centered
             :footer="null">
      <div class="picker-layout">
        <div class="picker-tree">
          <a-tree v-if="orgTree.length" :tree-data="orgTree" block-node :selected-keys="pickOrgKey ? [pickOrgKey] : []" @select="onPickOrg">
            <template #title="node"><span>{{ node.title }}</span></template>
          </a-tree>
          <a-empty v-else description="暂无组织" />
        </div>
        <div class="picker-users">
          <a-input v-model:value="userKeyword" placeholder="搜姓名 / 工号" allow-clear style="margin-bottom: 8px" />
          <div class="user-list">
            <div v-for="u in filteredUsers" :key="u.id" class="user-item" :class="{ active: pickUserId === u.id }" @click="pickUserId = u.id">
              <span>{{ u.name }}</span><span class="muted">{{ u.empNo }}</span>
            </div>
            <a-empty v-if="!filteredUsers.length" description="无成员" />
          </div>
        </div>
      </div>
      <template #footer>
        <a-space>
          <a-button @click="pickerOpen = false">取消</a-button>
          <a-button type="primary" :disabled="!pickUserId" @click="confirmPick">确定</a-button>
        </a-space>
      </template>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { useUserStore } from '@/stores/user'
import {
  listDelegates, saveDelegate, deleteDelegate, fetchApps, fetchBizTypes, fetchOrgTree, fetchOrgUsers,
  type ApprDelegate,
} from '@/api/approval'
import type { AppBrief, ApprovalBizType } from '@/api/approval'

const store = useUserStore()
const canManage = computed(() => store.can('approval:delegate:manage'))
const rows = ref<ApprDelegate[]>([])
const apps = ref<AppBrief[]>([])
const scenes = ref<ApprovalBizType[]>([])
const loading = ref(false)
const saving = ref(false)
const filterStatus = ref<string>('ALL')
const filterOwner = ref<string | undefined>(undefined)

/** 状态按当前时间实时推导，不存字段：停用 > 已过期 > 生效中 > 未开始（停用优先显示） */
type DelegateStatus = 'DISABLED' | 'ACTIVE' | 'UPCOMING' | 'EXPIRED'
function statusOf(r: ApprDelegate): DelegateStatus {
  if (r.enabled !== 1) return 'DISABLED'
  const now = Date.now()
  const start = r.startTime ? new Date(r.startTime).getTime() : NaN
  const end = r.endTime ? new Date(r.endTime).getTime() : NaN
  if (!Number.isNaN(end) && end < now) return 'EXPIRED'
  if (!Number.isNaN(start) && start > now) return 'UPCOMING'
  return 'ACTIVE'
}
const STATUS_META: Record<DelegateStatus, { label: string; color: string; weight: number }> = {
  ACTIVE: { label: '生效中', color: 'green', weight: 0 },
  UPCOMING: { label: '未开始', color: 'blue', weight: 1 },
  EXPIRED: { label: '已过期', color: 'default', weight: 2 },
  DISABLED: { label: '停用', color: 'default', weight: 3 },
}
function statusLabelOf(r: ApprDelegate) { return STATUS_META[statusOf(r)].label }
function statusColorOf(r: ApprDelegate) { return STATUS_META[statusOf(r)].color }

/** 先按状态权重（生效在前）排，同组内按创建时间倒序 */
const filteredRows = computed(() => {
  const list = rows.value.filter((r) => {
    if (filterStatus.value !== 'ALL' && statusOf(r) !== filterStatus.value) return false
    if (filterOwner.value && r.ownerId !== filterOwner.value) return false
    return true
  })
  return list.slice().sort((a, b) => {
    const w = STATUS_META[statusOf(a)].weight - STATUS_META[statusOf(b)].weight
    if (w !== 0) return w
    return String(b.createdAt || '').localeCompare(String(a.createdAt || ''))
  })
})

const ownerOptions = computed(() => {
  const map = new Map<string, string>()
  rows.value.forEach((r) => { if (r.ownerId) map.set(r.ownerId, r.ownerName || r.ownerId) })
  return Array.from(map, ([id, name]) => ({ id, name }))
})

const columns = [
  { title: '委托人', key: 'owner', width: 130 },
  { title: '被委托人', key: 'delegate', width: 130 },
  { title: '转签范围', key: 'scope', width: 180 },
  { title: '生效时间', key: 'period' },
  { title: '状态', key: 'enabled', width: 90 },
  { title: '备注', dataIndex: 'remark', key: 'remark', width: 160 },
  { title: '操作', key: 'action', width: 120 },
]

function fmtTime(s?: string) { return s ? String(s).replace('T', ' ').slice(0, 16) : '-' }
function appNameOf(code: string) { return apps.value.find((a) => a.code === code)?.name || code }
function bizNameOf(v: string) { return scenes.value.find((b) => b.bizType === v)?.bizName || v }

async function load() {
  loading.value = true
  try {
    rows.value = await listDelegates()
  } finally { loading.value = false }
}

const dialogOpen = ref(false)
const editingId = ref<string | undefined>()
const period = ref<[any, any] | null>(null)
const form = ref<ApprDelegate>(blankForm())

function blankForm(): ApprDelegate {
  return { ownerId: '', delegateId: '', appCode: undefined, bizType: undefined, startTime: '', endTime: '', enabled: 1, remark: '' }
}

/** 审批类型按所选应用过滤；历史「类型未登记 / 归属变化」的当前值补进下拉，避免编辑时显示丢失 */
const bizTypeOptions = computed(() => {
  const code = form.value.appCode
  const list = code ? scenes.value.filter((b) => b.appCode === code) : []
  const cur = form.value.bizType
  if (cur && !list.some((b) => b.bizType === cur)) {
    const known = scenes.value.find((b) => b.bizType === cur)
    list.push(known || { bizType: cur, bizName: cur, appCode: code || null })
  }
  return list
})

function onAppChange() {
  // 换应用即清空已选类型：类型属于旧应用，留着会与新应用错配（后端 8220 也会拒）
  form.value.bizType = undefined
}

function openCreate() {
  editingId.value = undefined
  form.value = blankForm()
  period.value = null
  dialogOpen.value = true
}
function openEdit(r: ApprDelegate) {
  editingId.value = r.id
  form.value = { ...r }
  // 历史「纯类型、无应用」配置：按 bizType 反查归属应用回填，让类型下拉正确显示且归属校验通过
  if (form.value.bizType && !form.value.appCode) {
    const s = scenes.value.find((b) => b.bizType === form.value.bizType)
    if (s?.appCode) form.value.appCode = s.appCode
  }
  period.value = r.startTime && r.endTime ? [r.startTime, r.endTime] : null
  dialogOpen.value = true
}

async function save() {
  if (!form.value.ownerId || !form.value.delegateId) { message.warning('请选择委托人与被委托人'); return }
  if (!period.value || !period.value[0] || !period.value[1]) { message.warning('请选择生效时间'); return }
  // 审批类型必须属于所选应用：先选应用再选类型，换应用会清空类型，这里再兜一道
  if (form.value.bizType) {
    const scene = scenes.value.find((b) => b.bizType === form.value.bizType)
    if (!scene || !scene.appCode || scene.appCode !== form.value.appCode) {
      message.warning('审批类型不属于所选应用，请重新选择'); return
    }
  }
  // 空串归一为 undefined（后端按 blankToNull 处理）
  form.value.appCode = form.value.appCode || undefined
  form.value.bizType = form.value.bizType || undefined
  // Jackson 反序列化 LocalDateTime 只认 ISO（T 分隔），空格格式会 400
  form.value.startTime = period.value[0].format('YYYY-MM-DDTHH:mm:ss')
  form.value.endTime = period.value[1].format('YYYY-MM-DDTHH:mm:ss')
  if (editingId.value) form.value.id = editingId.value
  saving.value = true
  try {
    await saveDelegate(form.value)
    message.success('已保存')
    dialogOpen.value = false
    await load()
  } catch (e: any) {
    const code = e?.code
    message.error(code === 8218 ? '同维度时段重叠，已存在转签'
      : code === 8220 ? '审批类型不属于所选应用'
      : e?.message || '保存失败')
  } finally { saving.value = false }
}

async function remove(r: ApprDelegate) {
  if (!r.id) return
  await deleteDelegate(r.id)
  message.success('已删除')
  await load()
}

// 选人
const pickerOpen = ref(false)
const pickerTarget = ref<'owner' | 'delegate'>('owner')
const orgTree = ref<any[]>([])
const orgUsers = ref<Array<{ id: string; name: string; empNo?: string }>>([])
const pickOrgKey = ref<string>()
const pickUserId = ref<string>()
const userKeyword = ref('')

async function openPicker(target: 'owner' | 'delegate') {
  pickerTarget.value = target
  pickOrgKey.value = undefined
  pickUserId.value = undefined
  userKeyword.value = ''
  orgUsers.value = []
  if (!orgTree.value.length) {
    const tree = await fetchOrgTree()
    orgTree.value = normalizeTree(tree)
  }
  pickerOpen.value = true
}
function normalizeTree(tree: any): any[] {
  const arr = Array.isArray(tree) ? tree : (tree?.children || tree?.records || [])
  return (arr as any[]).map((n: any) => ({
    key: String(n.id ?? n.key),
    title: n.name || n.title,
    isLeaf: n.leaf === true,
    children: n.children?.length ? normalizeTree(n.children) : undefined,
  }))
}
async function onPickOrg(keys: any[]) {
  const key = keys?.[0]
  if (!key) return
  pickOrgKey.value = String(key)
  orgUsers.value = (await fetchOrgUsers(key)) || []
}
const filteredUsers = computed(() => {
  const kw = userKeyword.value.trim().toLowerCase()
  if (!kw) return orgUsers.value
  return orgUsers.value.filter((u) => u.name?.toLowerCase().includes(kw) || u.empNo?.toLowerCase().includes(kw))
})
function confirmPick() {
  const u = orgUsers.value.find((x) => x.id === pickUserId.value)
  if (!u) return
  if (pickerTarget.value === 'owner') {
    form.value.ownerId = u.id
    form.value.ownerName = u.name
  } else {
    form.value.delegateId = u.id
    form.value.delegateName = u.name
  }
  pickerOpen.value = false
}

onMounted(async () => {
  try { apps.value = await fetchApps() } catch { apps.value = [] }
  try { scenes.value = await fetchBizTypes() } catch { scenes.value = [] }
  await load()
})
</script>

<style scoped>
.head-sub { font-size: 12px; margin-left: 8px; }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 12px 16px 0; flex-wrap: wrap; }
.filter-label { font-size: 13px; color: var(--text-2); }
.filter-tip { font-size: 12px; color: var(--text-5); margin-left: auto; }
.field-hint { color: var(--text-5); font-size: 12px; margin-top: 4px; }
.danger-link { color: #cf1322; }
.picker-layout { display: flex; gap: 12px; min-height: 320px; }
.picker-tree { width: 260px; border: 1px solid var(--line); border-radius: 6px; padding: 8px; overflow: auto; max-height: 360px; }
.picker-users { flex: 1; border: 1px solid var(--line); border-radius: 6px; padding: 8px; }
.user-list { max-height: 320px; overflow: auto; }
.user-item { display: flex; justify-content: space-between; padding: 8px 10px; border-radius: 4px; cursor: pointer; }
.user-item:hover { background: var(--bg-soft); }
.user-item.active { background: var(--tint-brand); }
.muted { color: var(--text-5); font-size: 12px; }
</style>
