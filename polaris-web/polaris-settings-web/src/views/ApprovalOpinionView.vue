<template>
  <div class="page-container opinion-page ft-page">
    <div class="page-root">
      <section class="panel ft-grow">
      <div class="panel-head ft-head">
        <span>
          常用审批意见
          <span class="muted head-sub">审批通过/驳回时快速选用 · 全局 + 应用专属</span>
        </span>
        <a-space :size="8">
          <a-button @click="load">刷新</a-button>
          <a-button v-if="canManage" type="primary" @click="openCreate">{{ store.permName('approval:opinion:manage', '新增意见') }}</a-button>
        </a-space>
      </div>

      <a-tabs v-model:active-key="activeTab" class="opinion-tabs">
        <a-tab-pane v-if="canApproveTab" key="APPROVE" :tab="store.permName('approval:opinion:approve-tab', '通过意见')" />
        <a-tab-pane v-if="canRejectTab" key="REJECT" :tab="store.permName('approval:opinion:reject-tab', '驳回意见')" />
      </a-tabs>

      <div class="panel-body table-body ft-table" v-top-scrollbar
           :class="{ 'empty-fill': !loading && !filteredRows.length }" style="--ft-min-width: 900px">
        <template v-if="!loading && !filteredRows.length">
          <div class="tbl-empty-fill">
            <div class="tbl-empty-head">
              <div v-for="c in columns" :key="c.key" class="tbl-empty-head-cell"
                   :style="c.width ? { flex: `0 0 ${c.width}px` } : { flex: '1 1 0' }">{{ c.title }}</div>
            </div>
            <div class="tbl-empty-body"><a-empty description="暂无常用意见" /></div>
          </div>
        </template>
        <a-table v-else :columns="columns" :data-source="filteredRows" :loading="loading" row-key="id" size="small"
                 :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'content'"><span class="op-content">{{ record.content }}</span></template>
            <template v-else-if="column.key === 'appCode'">
              <a-tag v-if="record.appCode" color="purple">{{ appNameOf(record.appCode) }}</a-tag>
              <a-tag v-else>全局</a-tag>
            </template>
            <template v-else-if="column.key === 'enabled'">
              <a-tag :color="record.enabled === 1 ? 'green' : 'default'">{{ record.enabled === 1 ? '启用' : '停用' }}</a-tag>
            </template>
            <template v-else-if="column.key === 'action'">
              <a-space v-if="canManage" :size="10">
                <a @click="openEdit(record)">编辑</a>
                <a-popconfirm title="确认删除？" @confirm="remove(record)">
                  <a class="danger-link">删除</a>
                </a-popconfirm>
              </a-space>
            </template>
          </template>
        </a-table>
      </div>
      </section>
    </div>

    <a-modal v-model:open="dialogOpen" :title="editingId ? '编辑意见' : '新增意见'" :width="520" centered
             :confirm-loading="saving" @ok="save" :ok-text="store.permName('approval:opinion:manage', '保存')">
      <a-form :label-col="{ span: 5 }" :wrapper-col="{ span: 19 }" style="margin-top: 16px">
        <a-form-item label="分组" required>
          <a-select v-model:value="form.groupType" style="width: 100%">
            <a-select-option value="APPROVE">通过</a-select-option>
            <a-select-option value="REJECT">驳回</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="归属应用">
          <a-select v-model:value="form.appCode" allow-clear show-search option-filter-prop="label" style="width: 100%" placeholder="全局（所有应用）">
            <a-select-option v-for="a in apps" :key="a.code" :value="a.code" :label="a.name">{{ a.name }}</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="意见内容" required>
          <a-input v-model:value="form.content" placeholder="如：同意，请按流程推进" />
        </a-form-item>
        <a-form-item label="排序">
          <a-input-number v-model:value="form.sort" :min="0" style="width: 120px" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { useUserStore } from '@/stores/user'
import { listOpinions, saveOpinion, deleteOpinion, fetchApps, type ApprovalOpinion, type AppBrief } from '@/api/approval'

const store = useUserStore()
const canManage = computed(() => store.can('approval:opinion:manage'))
const canApproveTab = computed(() => store.can('approval:opinion:approve-tab') || store.isSuperAdmin)
const canRejectTab = computed(() => store.can('approval:opinion:reject-tab') || store.isSuperAdmin)

const rows = ref<ApprovalOpinion[]>([])
const apps = ref<AppBrief[]>([])
const loading = ref(false)
const saving = ref(false)
const activeTab = ref<'APPROVE' | 'REJECT'>('APPROVE')
const columns = [
  { title: '意见内容', key: 'content' },
  { title: '归属应用', key: 'appCode', width: 160 },
  { title: '排序', dataIndex: 'sort', key: 'sort', width: 80 },
  { title: '状态', key: 'enabled', width: 90 },
  { title: '操作', key: 'action', width: 120 },
]

function appNameOf(code: string) { return apps.value.find((a) => a.code === code)?.name || code }
const filteredRows = computed(() => rows.value.filter((r) => r.groupType === activeTab.value))

async function load() {
  loading.value = true
  try { rows.value = await listOpinions() } finally { loading.value = false }
}

const dialogOpen = ref(false)
const editingId = ref<string | undefined>()
const form = ref<ApprovalOpinion>(blankForm())
function blankForm(): ApprovalOpinion { return { groupType: 'APPROVE', content: '', sort: 0, enabled: 1 } }

function openCreate() {
  editingId.value = undefined
  form.value = blankForm()
  form.value.groupType = activeTab.value
  dialogOpen.value = true
}
function openEdit(r: ApprovalOpinion) {
  editingId.value = r.id
  form.value = { ...r }
  dialogOpen.value = true
}
async function save() {
  if (!form.value.content?.trim()) { message.warning('请填写意见内容'); return }
  if (editingId.value) form.value.id = editingId.value
  saving.value = true
  try {
    await saveOpinion(form.value)
    message.success('已保存')
    dialogOpen.value = false
    await load()
  } finally { saving.value = false }
}
async function remove(r: ApprovalOpinion) {
  if (!r.id) return
  await deleteOpinion(r.id)
  message.success('已删除')
  await load()
}

// tab 无授权时自动切到有授权的
watch(activeTab, (tab) => {
  if (tab === 'APPROVE' && !canApproveTab.value && canRejectTab.value) activeTab.value = 'REJECT'
  if (tab === 'REJECT' && !canRejectTab.value && canApproveTab.value) activeTab.value = 'APPROVE'
}, { immediate: true })

onMounted(async () => {
  try { apps.value = await fetchApps() } catch { apps.value = [] }
  await load()
})
</script>

<style scoped>
.head-sub { font-size: 12px; margin-left: 8px; }
.op-content { color: var(--text-1); }
.danger-link { color: #cf1322; }
.muted { color: var(--text-5); font-size: 12px; }
/* 左右各留 14px，与 panel-head 标题、表头左边缘对齐；底部不额外留白，
   让 tab 紧贴下方表格。a-tab-pane 是空的（内容在 tabs 外），AntDV 仍渲染
   .ant-tabs-content-holder 占一段空白，隐藏它去掉 tab 与表头之间的多余间距。 */
.opinion-tabs { padding: 0 14px; }
.opinion-tabs :deep(.ant-tabs-content-holder) { display: none; }
</style>
