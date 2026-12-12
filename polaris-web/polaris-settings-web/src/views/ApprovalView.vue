<template>
  <a-layout class="page-container at-root">
    <a-layout-sider width="260" class="approval-nav-sider" :theme="theme.mode === 'dark' ? 'dark' : 'light'">
      <a-tree
        class="approval-nav-tree"
        :tree-data="treeData"
        :selected-keys="selectedApp ? ['app:' + selectedApp] : []"
        :expanded-keys="expandedKeys"
        block-node
        @select="onSelectApp"
        @expand="onExpand"
      >
        <template #title="node">
          <span :class="navTitleClass(String(node.key))">{{ node.title }}</span>
        </template>
      </a-tree>
      <a-empty v-if="!treeData.length" :image-style="{ height: '40px' }" description="暂无应用" />
    </a-layout-sider>

    <a-layout-content class="at-content">
      <section class="panel">
            <div class="panel-head">
              <span>
                审批模板 · {{ selectedAppName || '全部' }}
                <a v-if="selectedApp" class="at-clear" @click="clearSelect">查看全部</a>
              </span>
              <a-space :size="8">
                <a-button v-if="store.can('approval:template:refresh')" @click="loadAll">{{ store.permName('approval:template:refresh', '刷新') }}</a-button>
                <a-button v-if="store.can('approval:manage')" type="primary" @click="openEditor()">{{ store.permName('approval:manage', '新建模板') }}</a-button>
              </a-space>
            </div>
            <div class="panel-body table-body ft-scroll ft-table approval-table-scroll" v-top-scrollbar
                 :class="{ 'empty-fill': !loading && !pagedTemplates.length }" style="--ft-min-width: 980px">
              <a-table
                :columns="tplColumns"
                :data-source="pagedTemplates"
                :loading="loading"
                row-key="id"
                size="small"
                :pagination="false"
                :class="{ 'tbl-empty-mode': !loading && !pagedTemplates.length }"
              >
                <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无数据" /></div></template>
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'code'">
                    <a-tooltip :title="record.code" placement="topLeft">
                      <span class="mono">{{ record.code }}</span>
                    </a-tooltip>
                  </template>
                  <template v-if="column.key === 'bizType'">
                    <span class="mono">{{ record.bizType }}</span>
                  </template>
                  <template v-if="column.key === 'shape'">
                    <span>{{ record.stepCount }} 步 · {{ record.nodeCount }} 分支</span>
                  </template>
                  <template v-if="column.key === 'running'">
                    <a-badge
                      :count="record.runningCount || 0"
                      :number-style="{ backgroundColor: record.runningCount ? '#faad14' : '#d9d9d9' }"
                      :title="`在途 ${record.runningCount || 0} 单`"
                    />
                  </template>
                  <template v-if="column.key === 'enabled'">
                    <a-switch
                      :checked="record.enabled === 1"
                      :disabled="!store.can('approval:manage')"
                      size="small"
                      @change="(v: boolean) => onToggle(record, v)"
                    />
                  </template>
                  <template v-if="column.key === 'action'">
                    <a-space :size="12">
                      <a v-if="store.can('approval:manage')" @click="openEditor(record)">{{ store.permName('approval:manage:edit', '编辑') }}</a>
                      <a v-if="store.can('approval:manage')" @click="openPage(record)">{{ store.permName('approval:manage:page-config', '页面配置') }}</a>
                      <a
                        v-if="store.can('approval:manage') && !(record.runningCount > 0)"
                        class="danger"
                        @click="removeTpl(record)"
                      >{{ store.permName('approval:manage:delete', '删除') }}</a>
                      <a-tooltip v-else-if="record.runningCount > 0" title="有在途单据，不允许删除">
                        <span class="muted">在途</span>
                      </a-tooltip>
                    </a-space>
                  </template>
                </template>
              </a-table>
            </div>
            <div class="list-pager">
              <a-pagination
                v-model:current="pageNum"
                v-model:page-size="pageSize"
                :total="filteredTemplates.length"
                :page-size-options="['10', '20', '50', '100']"
                :show-total="(total: number) => `共 ${total} 条`"
                show-size-changer
                size="small"
                @show-size-change="onPageSizeChange"
              />
            </div>
          </section>
        </a-layout-content>

    <!-- ==================== 模板编辑抽屉 ==================== -->
    <a-drawer
      v-model:open="editorOpen"
      :title="editingId ? `编辑模板 · ${editForm.name}` : '新建审批模板'"
      :width="'min(1440px, 94vw)'"
      :body-style="{ padding: '16px' }"
      destroy-on-close
    >
      <div class="editor-body">
        <!-- 基本信息 -->
        <section class="card">
          <div class="card-title">基本信息</div>
          <a-form layout="vertical" class="compact">
            <div class="grid-3">
              <a-form-item label="模板编码" required>
                <a-input v-model:value="editForm.code" placeholder="如 ehr.onboard.v2" :disabled="!!editingId" />
              </a-form-item>
              <a-form-item label="模板名称" required>
                <a-input v-model:value="editForm.name" placeholder="如 入职审批" />
              </a-form-item>
              <a-form-item label="业务类型 bizType" required>
                <a-select
                  v-model:value="editForm.bizType"
                  placeholder="从业务场景里选（没有就先去「业务场景」页签注册）"
                  :disabled="!!editingId"
                  :options="sceneOptions"
                  show-search
                  option-filter-prop="label"
                  @change="onScenePick"
                />
              </a-form-item>
              <a-form-item label="业务侧名称">
                <a-input v-model:value="editForm.bizName" placeholder="选业务类型后自动带出，可改" />
              </a-form-item>
              <a-form-item label="所属应用">
                <a-select
                  v-model:value="editForm.appCode"
                  placeholder="选择应用"
                  :options="appOptions"
                  show-search
                  option-filter-prop="label"
                />
              </a-form-item>
              <a-form-item label="备注">
                <a-input v-model:value="editForm.remark" placeholder="可选" />
              </a-form-item>
            </div>
          </a-form>
        </section>

        <!-- 审批流程编辑器：仅保留流程图模式 -->
        <ApprovalFlowEditor :steps="editSteps" :points="bizPoints"
                            :all-points="allPoints" :biz-label="bizSceneName" @pick-user="openUserPicker" />
      </div>

      <template #footer>
        <a-space>
          <a-button @click="editorOpen = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="saveTemplate">保存模板</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- ==================== 页面配置抽屉 ==================== -->
    <a-drawer
      v-model:open="pageOpen"
      :title="`审批页面配置 · ${pageTarget?.name || ''}`"
      :width="'min(1120px, 94vw)'"
      :body-style="{ padding: '16px' }"
      destroy-on-close
    >
      <a-alert
        class="page-alert"
        type="info"
        show-icon
        message="审批弹窗的信息区由这里配置：左侧字段池 → 中间分组 → 右侧改属性。字段来源 FORM=冻结快照 / ENTITY=实时业务方 / DERIVED=派生 / SYSTEM=系统字段 / TABLE=业务库里真绑定的表（绑定关系在「业务场景」页配置）。"
      />
      <ApprovalPageDesigner
        v-model="pageForm.config"
        :field-pool="pageFieldPool"
        :biz-name="pageTarget?.bizName || ''"
      />

      <template #footer>
        <a-space>
          <a-button @click="pageOpen = false">取消</a-button>
          <a-button type="primary" :loading="savingPage" @click="savePageCfg">保存页面配置</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- ==================== 选人弹窗：组织树 + 成员列表 ==================== -->
    <a-modal
      v-model:open="userPickOpen"
      title="选择审批人（按组织）"
      width="720px"
      :footer="null"
      destroy-on-close
    >
      <div class="picker">
        <div class="picker-left">
          <a-spin :spinning="orgTreeLoading">
            <a-input-search
              v-model:value="orgKeyword"
              size="small"
              placeholder="搜索组织"
              class="picker-search"
              @change="onOrgSearch"
            />
            <a-tree
              v-if="orgTreeData.length"
              :tree-data="orgTreeData"
              :field-names="{ children: 'children', title: 'name', key: 'id' }"
              :expanded-keys="orgExpanded"
              :selected-keys="selectedOrgId ? [selectedOrgId] : []"
              block-node
              @expand="(k: Key[]) => (orgExpanded = k)"
              @select="onOrgSelect"
            />
            <a-empty v-else-if="!orgTreeLoading" :image-style="{ height: '40px' }" description="无组织数据" />
          </a-spin>
        </div>
        <div class="picker-right">
          <a-spin :spinning="orgUsersLoading">
            <div class="picker-head">
              <span class="small muted">{{ selectedOrgName || '先选左侧组织' }}</span>
              <a-input-search
                v-model:value="userKeyword"
                size="small"
                placeholder="搜姓名 / 工号"
                style="width: 160px"
              />
            </div>
            <div class="user-list">
              <div
                v-for="u in filteredOrgUsers"
                :key="u.id"
                class="user-row"
                :class="{ active: pickedUser?.id === u.id }"
                @click="pickedUser = u"
              >
                <span class="user-name">{{ u.name }}</span>
                <span class="small muted">{{ u.empNo }}</span>
              </div>
              <a-empty
                v-if="selectedOrgId && !filteredOrgUsers.length && !orgUsersLoading"
                description="该组织下没有可派单的成员（需已开户且在职）"
                :image-style="{ height: '40px' }"
              />
              <div v-if="!selectedOrgId" class="picker-tip muted small">组织下仅显示已开户、未离职的成员——没开户的账号派不了审批任务</div>
            </div>
          </a-spin>
        </div>
      </div>
    <div class="picker-footer">
      <a-button size="small" @click="userPickOpen = false">取消</a-button>
      <a-button type="primary" size="small" :disabled="!pickedUser" @click="confirmUser">
        确定{{ pickedUser ? `：${pickedUser.name}` : '' }}
      </a-button>
    </div>
    </a-modal>
  </a-layout>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import type { Key } from 'ant-design-vue/es/_util/type'
import { message, Modal } from 'ant-design-vue'
import {
  type AppBrief,
  type ApprovalTemplate,
  type BizScene,
  type BusinessPoint,
  type FlowStep,
  type NodeEdit,
  type OrgNodeLite,
  type OrgUser,
  type TableBinding,
  type TemplateSaveBody,
  columnFormat,
  fetchEntityColumns,
  fromWireSteps,
  toSaveSteps,
  createTemplate,
  deleteTemplate,
  fetchApps,
  fetchOrgTree,
  fetchOrgUsers,
  getTemplate,
  listScenes,
  listTemplates,
  savePage,
  toggleTemplate,
  updateTemplate,
  validateCondition
} from '@/api/approval'
import ApprovalFlowEditor from '@/components/ApprovalFlowEditor.vue'
import ApprovalPageDesigner from '@/components/ApprovalPageDesigner.vue'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'

const store = useUserStore()
const theme = useThemeStore()

/* ---------------- 列表 ---------------- */

const loading = ref(false)
const templates = ref<ApprovalTemplate[]>([])
const scenes = ref<BizScene[]>([])
const sceneLoading = ref(false)
/**
 * 应用列表同时供左侧树 treeData 使用，必须声明在 treeData 之前：
 * 左树的 watch(treeData, …, { immediate: true }) 会在 setup 阶段立即求值，
 * 变量若声明在后面会触发 TDZ，导致整个组件 setup 抛错、页面白屏。
 */
const apps = ref<AppBrief[]>([])

const tplColumns = [
  { title: '编码', key: 'code', width: 170, ellipsis: true },
  { title: '名称', dataIndex: 'name', width: 150 },
  { title: 'bizType', key: 'bizType', width: 150, ellipsis: true },
  { title: '流程形状', key: 'shape', width: 130 },
  { title: '版本', dataIndex: 'version', width: 64 },
  { title: '在途', key: 'running', width: 64 },
  { title: '启用', key: 'enabled', width: 70 },
  { title: '操作', key: 'action', width: 170 }
]

async function loadAll() {
  pageNum.value = 1
  loading.value = true
  try {
    templates.value = (await listTemplates()) || []
  } catch (e) {
    message.error((e as Error).message)
  } finally {
    loading.value = false
  }
  loadScenes()
}

async function loadScenes() {
  sceneLoading.value = true
  try {
    scenes.value = (await listScenes()) || []
  } catch {
    /* 场景拉不到不挡模板页 */
  } finally {
    sceneLoading.value = false
  }
}

/* ---------------- 左树：应用维度 ---------------- */

const selectedApp = ref('')
const selectedAppName = ref('')

/**
 * 左树按应用维度，扁平一级；以启用应用为基准，兜底模板里出现的应用。
 * 标题显示应用名 + 模板数（不展示编码）。
 */
const treeData = computed(() => {
  const known = new Map<string, string>()
  for (const a of apps.value) known.set(a.code, a.name)
  for (const t of templates.value) if (t.appCode && !known.has(t.appCode)) known.set(t.appCode, t.appCode)
  const counts = new Map<string, number>()
  for (const t of templates.value) if (t.appCode) counts.set(t.appCode, (counts.get(t.appCode) || 0) + 1)
  const arr = [...known.entries()].map(([code, name]) => ({
    key: `app:${code}`,
    title: `${name}（${counts.get(code) || 0}）`,
    isLeaf: true
  }))
  arr.sort((a, b) => a.title.localeCompare(b.title, 'zh'))
  return arr
})

/* ---------------- 左树统一样式与展开（三个审批菜单共用同一套 class） ---------------- */

/** 本页只有一级应用节点，字重按「应用」这一层走，与另外两页同层一致 */
const navTitleClass = (_key: string) => 'approval-nav-title-app'

/**
 * 默认全展开：这棵树目前是扁平一级、本来就全部可见，仍与另外两页保持同一套受控写法，
 * 后续若给应用加子节点，会自动展开且不会覆盖用户手动折叠。
 */
const expandedKeys = ref<string[]>([])
watch(
  treeData,
  (nodes) => {
    const parents: string[] = []
    const walk = (list: { key: string; children?: any[] }[]) =>
      list.forEach((n) => {
        if (n.children?.length) {
          parents.push(n.key)
          walk(n.children)
        }
      })
    walk(nodes)
    const known = new Set(expandedKeys.value)
    const added = parents.filter((k) => !known.has(k))
    if (added.length) expandedKeys.value = [...expandedKeys.value, ...added]
  },
  { immediate: true }
)
function onExpand(keys: (string | number)[]) {
  expandedKeys.value = keys.map(String)
}

const filteredTemplates = computed(() =>
  selectedApp.value ? templates.value.filter((t) => t.appCode === selectedApp.value) : templates.value
)

/** 列表分页：表格区只管纵横滚动，分页条独立贴面板右下，横向滚动条自然落在分页上方 */
const pageNum = ref(1)
const pageSize = ref(20)
const pagedTemplates = computed(() => {
  const start = (pageNum.value - 1) * pageSize.value
  return filteredTemplates.value.slice(start, start + pageSize.value)
})
function onPageSizeChange() {
  pageNum.value = 1
}

function onSelectApp(keys: string[]) {
  pageNum.value = 1
  const key = keys[0]
  if (!key || !key.startsWith('app:')) return
  selectedApp.value = key.slice(4)
  selectedAppName.value = apps.value.find((a) => a.code === selectedApp.value)?.name || selectedApp.value
}

/** 取消应用筛选，回到默认的全量视图 */
function clearSelect() {
  pageNum.value = 1
  selectedApp.value = ''
  selectedAppName.value = ''
}

async function onToggle(record: ApprovalTemplate, v: boolean) {
  try {
    await toggleTemplate(record.id, v ? 1 : 0)
    record.enabled = v ? 1 : 0
    message.success(v ? '已启用' : '已停用')
  } catch (e) {
    message.error((e as Error).message)
  }
}

function removeTpl(record: ApprovalTemplate) {
  Modal.confirm({
    title: `删除模板「${record.name}」？`,
    content: '步骤、分支与页面配置一并删除，不可恢复。',
    okText: '删除',
    okButtonProps: { danger: true },
    onOk: async () => {
      try {
        await deleteTemplate(record.id)
        message.success('已删除')
        loadAll()
      } catch (e) {
        message.error((e as Error).message)
      }
    }
  })
}

/* ---------------- 模板编辑 ---------------- */

const editorOpen = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)
const editForm = reactive({ code: '', name: '', appCode: '', bizType: '', bizName: '', remark: '' })
/** 编辑器持有流程树；保存时按 DFS 展平，加载时按 parentNodeId 还原 */
const editSteps = ref<FlowStep[]>([])

/**
 * 所有场景的业务点并集：只用于把存量模板里的 FIELD:xxx:TYPE 编码翻回中文名。
 * 存量模板可能引用了当前场景没配置的业务点（如付款计划模板引用 dept），
 * 只查当前场景会漏、下拉退回显示编码；这里聚合全部场景保证能查到中文名。
 * 注意：它只用于「显示」，可选业务点仍以 bizPoints 为准（跨场景不允许选）。
 */
const allPoints = computed<BusinessPoint[]>(() => {
  const map = new Map<string, BusinessPoint>()
  for (const s of scenes.value) {
    let arr: BusinessPoint[] = []
    try { arr = JSON.parse(s.formSchema || '[]') } catch { arr = [] }
    for (const p of arr) if (p?.code && !map.has(p.code)) map.set(p.code, p)
  }
  return [...map.values()]
})

/** 条件构建器的业务点池：只取当前模板所属业务场景配置的业务点，跨场景的业务点不允许选 */
const bizPoints = computed<BusinessPoint[]>(() => {
  const bt = (editForm.bizType || '').trim()
  if (!bt) return []
  const hit = scenes.value.find((s) => s.bizType === bt)
  if (!hit) return []
  let arr: BusinessPoint[] = []
  try { arr = JSON.parse(hit.formSchema || '[]') } catch { arr = [] }
  const map = new Map<string, BusinessPoint>()
  for (const p of arr) if (p?.code && !map.has(p.code)) map.set(p.code, p)
  return [...map.values()]
})

/** 当前业务场景名：给条件构建器做提示用 */
const bizSceneName = computed(() => {
  const bt = (editForm.bizType || '').trim()
  const hit = scenes.value.find((s) => s.bizType === bt)
  return hit?.bizName || bt
})

let flowSeq = 0
function newCid() { return `v${Date.now().toString(36)}${(++flowSeq).toString(36)}` }

function emptyNode(name = '审批人'): NodeEdit {
  return {
    cid: newCid(), name, conditionExpr: '', approveMode: 'ANY',
    allowSelf: false, skipSame: true, onEmpty: 'SKIP', approvers: []
  }
}
function emptyStep(): FlowStep {
  return { cid: newCid(), kind: 'approver', name: '', conditionExpr: '', slaHours: 24, nodes: [emptyNode()] }
}
function formNodes(st: FlowStep): NodeEdit[] {
  return st.kind === 'gateway' ? (st.branches || []).map((b) => b.card) : st.nodes
}

/** 保存前的结构校验：递归覆盖所有分支子链，深度上限 3 层 */
function validateFlow(list: FlowStep[], depth: number): string | null {
  if (depth > 3) return '条件分支最多嵌套 3 层'
  for (const s of list) {
    if (!s.name.trim()) return '有节点缺少名称'
    const nodes = formNodes(s)
    if (!nodes.length) return `步骤「${s.name}」至少要有一个审批分支`
    for (const nd of nodes) {
      if (!nd.approvers.length) return `步骤「${s.name}」有分支没有配置审批人`
      for (const r of nd.approvers) {
        if ((r.type === 'ROLE' || r.type === 'ORG_LEADER_BY_NAME') && !r.code?.trim()) {
          return `步骤「${s.name}」：${r.type === 'ROLE' ? '请选择角色' : '请选择组织'}`
        }
        if (r.type === 'USER' && !r.userId) return `步骤「${s.name}」：指定账号需要选择人员`
      }
    }
    if (s.kind === 'gateway') {
      let fallbacks = 0
      for (const b of s.branches || []) {
        if (b.isFallback) fallbacks++
        else if (!b.conditionExpr?.trim()) return `分支「${b.name}」缺少生效条件`
      }
      if (fallbacks > 1) return `步骤「${s.name}」最多只能有 1 个兜底分支`
      for (const b of s.branches || []) {
        const err = validateFlow(b.chain || [], depth + 1)
        if (err) return err
      }
    }
  }
  return null
}

/** 展平整棵树的所有步骤（含分支子链），用于 SLA 等步骤级字段的保存前校验 */
function allSteps(list: FlowStep[]): FlowStep[] {
  const out: FlowStep[] = []
  const walk = (arr: FlowStep[]) => {
    for (const s of arr) {
      out.push(s)
      if (s.kind === 'gateway') {
        for (const b of s.branches || []) walk(b.chain || [])
      }
    }
  }
  walk(list)
  return out
}

/** 收集整棵树里的所有 SpEL 表达式（步骤 / 分支 / 普通节点） */
function allExprs(list: FlowStep[]): { label: string; expr: string }[] {
  const out: { label: string; expr: string }[] = []
  const walk = (arr: FlowStep[]) => {
    for (const s of arr) {
      if (s.conditionExpr?.trim()) out.push({ label: `步骤「${s.name || '未命名'}」`, expr: s.conditionExpr.trim() })
      if (s.kind === 'gateway') {
        for (const b of s.branches || []) {
          if (!b.isFallback && b.conditionExpr?.trim()) {
            out.push({ label: `分支「${b.name || '未命名'}」`, expr: b.conditionExpr.trim() })
          }
          walk(b.chain || [])
        }
      } else {
        for (const n of s.nodes) {
          if (n.conditionExpr?.trim()) out.push({ label: `节点「${n.name || '未命名'}」`, expr: n.conditionExpr.trim() })
        }
      }
    }
  }
  walk(list)
  return out
}

/** SpEL 关键字：这些不是业务点，别当成未配置的变量报错 */
const SPEL_KEYWORDS = new Set([
  'and', 'or', 'not', 'true', 'false', 'null', 'eq', 'ne', 'gt', 'lt', 'ge', 'le',
  'div', 'mod', 'instanceof', 'between', 'matches'
])

/** 从表达式里提取引用的变量名（先剔除字符串字面量，避免把 'annual' 当变量） */
function exprVars(expr: string): string[] {
  const cleaned = expr.replace(/'[^']*'/g, "''").replace(/"[^"]*"/g, '""')
  const found = new Set<string>()
  const re = /[A-Za-z_][A-Za-z0-9_]*/g
  let m: RegExpExecArray | null
  while ((m = re.exec(cleaned))) {
    const name = m[0]
    // 点后面的是属性/方法名（mobile.contains 里的 contains），不算业务点
    if (cleaned[m.index - 1] === '.') continue
    // 紧跟左括号的是方法调用，也不算业务点
    if (/^\s*\(/.test(cleaned.slice(m.index + name.length))) continue
    if (!SPEL_KEYWORDS.has(name.toLowerCase())) found.add(name)
  }
  return [...found]
}

/* ---------------- 选人弹窗：组织树 + 成员 ---------------- */

/** 扁平组织 → antd 树；禁用组织置灰但保留可选（里面可能还有在职人员） */
interface OrgTreeNode extends OrgNodeLite {
  children?: OrgTreeNode[]
  disabled?: boolean
}

const userPickOpen = ref(false)
const userPickTarget = ref<{ userId?: number | string | null; userName?: string } | null>(null)

const orgTreeLoading = ref(false)
const orgRaw = ref<OrgNodeLite[]>([])
const orgTreeData = ref<OrgTreeNode[]>([])
const orgExpanded = ref<Key[]>([])
const orgKeyword = ref('')
const selectedOrgId = ref<string>('')
const selectedOrgName = ref('')

const orgUsersLoading = ref(false)
const orgUsers = ref<OrgUser[]>([])
const userKeyword = ref('')
const pickedUser = ref<OrgUser | null>(null)

function buildOrgTree(list: OrgNodeLite[], kw: string): OrgTreeNode[] {
  const map = new Map<string, OrgTreeNode>()
  for (const n of list) {
    map.set(n.id, { ...n, children: [] })
  }
  const roots: OrgTreeNode[] = []
  for (const n of map.values()) {
    if (n.parentId && map.has(n.parentId)) {
      map.get(n.parentId)!.children!.push(n)
    } else {
      roots.push(n)
    }
  }
  // 命中关键字时把不匹配的枝叶剪掉，但保留命中节点的祖先链
  if (kw.trim()) {
    const k = kw.trim().toLowerCase()
    const keep = (n: OrgTreeNode): boolean => {
      const self = n.name.toLowerCase().includes(k)
      n.children = (n.children || []).filter(keep)
      return self || n.children.length > 0
    }
    return roots.filter(keep)
  }
  return roots
}

function collectIds(nodes: OrgTreeNode[], acc: Key[] = []): Key[] {
  for (const n of nodes) {
    acc.push(n.id)
    if (n.children?.length) collectIds(n.children, acc)
  }
  return acc
}

async function loadOrgTree() {
  orgTreeLoading.value = true
  try {
    orgRaw.value = (await fetchOrgTree()) || []
    orgTreeData.value = buildOrgTree(orgRaw.value, orgKeyword.value)
    // 首次加载全展开，关键字过滤后也全展开方便看命中
    orgExpanded.value = collectIds(orgTreeData.value)
  } catch (e) {
    message.error((e as Error).message || '组织树加载失败')
  } finally {
    orgTreeLoading.value = false
  }
}

function onOrgSearch() {
  orgTreeData.value = buildOrgTree(orgRaw.value, orgKeyword.value)
  orgExpanded.value = collectIds(orgTreeData.value)
}

async function onOrgSelect(keys: Key[]) {
  const id = keys.length ? String(keys[0]) : ''
  if (!id || id === selectedOrgId.value) return
  selectedOrgId.value = id
  const node = orgRaw.value.find((n) => n.id === id)
  selectedOrgName.value = node?.name || ''
  pickedUser.value = null
  orgUsersLoading.value = true
  orgUsers.value = []
  try {
    orgUsers.value = (await fetchOrgUsers(id)) || []
  } catch (e) {
    message.error((e as Error).message || '成员加载失败')
  } finally {
    orgUsersLoading.value = false
  }
}

const filteredOrgUsers = computed(() => {
  const k = userKeyword.value.trim().toLowerCase()
  if (!k) return orgUsers.value
  return orgUsers.value.filter(
    (u) => u.name.toLowerCase().includes(k) || (u.empNo || '').toLowerCase().includes(k)
  )
})

function openUserPicker(r: { userId?: number | string | null; userName?: string }) {
  userPickTarget.value = r
  pickedUser.value = null
  selectedOrgId.value = ''
  selectedOrgName.value = ''
  orgUsers.value = []
  userKeyword.value = ''
  orgKeyword.value = ''
  userPickOpen.value = true
  loadOrgTree()
}

function confirmUser() {
  if (!pickedUser.value || !userPickTarget.value) return
  userPickTarget.value.userId = pickedUser.value.id
  userPickTarget.value.userName = pickedUser.value.name
  userPickOpen.value = false
}

async function openEditor(record?: ApprovalTemplate) {
  editingId.value = record?.id ?? null
  Object.assign(editForm, {
    code: record?.code || '',
    name: record?.name || '',
    appCode: record?.appCode || selectedApp.value,
    bizType: record?.bizType || '',
    bizName: record?.bizName || '',
    remark: record?.remark || ''
  })
  editSteps.value = [emptyStep()]
  if (record) {
    try {
      const d = await getTemplate(record.id)
      const tree = fromWireSteps(d.steps || [])
      editSteps.value = tree.length ? tree : [emptyStep()]
    } catch (e) {
      message.error((e as Error).message)
      return
    }
  }
  editorOpen.value = true
}

async function saveTemplate() {
  if (!editForm.code.trim() || !editForm.name.trim() || !editForm.bizType.trim()) {
    message.warning('编码、名称、bizType 都是必填')
    return
  }
  const vErr = validateFlow(editSteps.value, 0)
  if (vErr) {
    message.warning(vErr)
    return
  }
  const badSla = allSteps(editSteps.value).find(
    (s) => s.slaHours != null && (!Number.isInteger(s.slaHours) || s.slaHours <= 0)
  )
  if (badSla) {
    message.warning(`步骤「${badSla.name || '未命名'}」的超时提醒阈值必须是大于 0 的整数，或留空表示不提醒`)
    return
  }
  // 条件只允许引用当前业务场景的业务点，再交给后端编译校验
  const allowed = new Set(bizPoints.value.map((p) => p.code))
  for (const { label, expr } of allExprs(editSteps.value)) {
    const bad = exprVars(expr).filter((v) => !allowed.has(v))
    if (bad.length) {
      message.error(
        `${label}的条件引用了当前业务场景未配置的业务点：${bad.join('、')}。` +
        (allowed.size ? `可选：${[...allowed].join('、')}` : '该业务场景还没有配置业务点，请先到「业务场景」里添加。')
      )
      return
    }
    const r = await validateCondition(expr)
    if (!r.ok) {
      message.error(`条件不合法：${r.error}（${expr}）`)
      return
    }
  }

  const body: TemplateSaveBody = {
    code: editForm.code.trim(),
    name: editForm.name.trim(),
    appCode: editForm.appCode.trim(),
    bizType: editForm.bizType.trim(),
    bizName: editForm.bizName.trim(),
    enabled: 1,
    remark: editForm.remark,
    // DFS 前序展平；clientId / parentNodeRef 由后端换成真实雪花 ID 并重算路径
    steps: toSaveSteps(editSteps.value)
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateTemplate(editingId.value, body)
      message.success('模板已更新（新发起的单按新版本流程走）')
    } else {
      await createTemplate(body)
      message.success('模板已创建')
    }
    editorOpen.value = false
    loadAll()
  } catch (e) {
    message.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

/* ---------------- 页面配置 ---------------- */

const pageOpen = ref(false)
const pageTarget = ref<ApprovalTemplate | null>(null)
const savingPage = ref(false)
// 视图/渲染模式当前只有 APPROVAL/SECTIONS 有真实渲染实现；不再暴露无实现的下拉。
// 仍从后台读取并原样回写，避免覆盖存量 ROUTE 等自定义页面配置。
const pageForm = reactive({ view: 'APPROVAL', renderMode: 'SECTIONS', config: '' })

/**
 * 页面配置器字段池条目。
 * <p>
 * 所有绑定的表（主表 / 子表）都<b>按列逐项展开</b>，code 统一为「表名.列名」，
 * 每一列都能单独点 ＋ 加入表单；也能被加进画布里的「表格」控件作为一列（见 ApprovalPageDesigner）。
 * tableKind 只区分主体表与子表：子表在运行时 values[表名] 是行数组，可作为表格的数据源；
 * 主表是单行，不能当表格数据源。列怎么摆全由页面配置决定，绑定里不再存关联方式。
 * 池项本身只存在于内存，不会写进页面配置 JSON（写进去的是用户实际选中的字段 / 表格列）。
 */
interface PagePoolItem {
  code: string
  name: string
  source?: string
  format?: string
  table?: string
  tableLabel?: string
  /** MAIN=主体表（单行）/ SUB=子表（按外键反查多行，可作表格数据源） */
  tableKind?: 'MAIN' | 'SUB'
}

/** 页面配置器的字段池：取当前模板所属业务场景的 fieldSchema（与 formSchema 同源镜像） + 数据表真绑定的列 */
const pageFieldPool = computed<PagePoolItem[]>(() => {
  const bt = pageTarget.value?.bizType || ''
  const base: { code: string; name: string; source?: string; format?: string }[] = []
  if (bt) {
    const hit = scenes.value.find((s) => s.bizType === bt)
    if (hit?.fieldSchema) {
      let arr: { code: string; name?: string; source?: string; format?: string }[] = []
      try {
        arr = JSON.parse(hit.fieldSchema || '[]')
      } catch {
        arr = []
      }
      for (const p of arr || []) {
        if (p && p.code) base.push({ code: p.code, name: p.name || p.code, source: p.source, format: p.format })
      }
    }
  }
  // 数据表真绑定：主表 / 一对一子表 / 一对多子表一律按列逐项展开（key=表名.列名）
  // 一对多子表的列加到普通表单时运行时取首行，加到「表格」控件时按物理列名逐行渲染。
  return [...base, ...tableFieldPool.value]
})

/* ---------------- 数据表真绑定（配置入口在「业务场景」页，这里只消费） ---------------- */

/** 绑定依赖的所属应用：以<b>场景</b>的 appCode 为准（绑定就存在场景上），模板的作为兜底 */
const bindingAppCode = computed(() => {
  const bizType = pageTarget.value?.bizType || ''
  const sc = scenes.value.find((s) => s.bizType === bizType)
  return sc?.appCode || pageTarget.value?.appCode || ''
})

/** 真绑定列注入字段池：所有绑定表都逐列展开（主表 / 一对一 / 一对多同款），每列可单独加入表单或表格 */
const tableFieldPool = ref<PagePoolItem[]>([])

/** 从场景已存 tableBindings 解析出绑定结构（没有则返回 null） */
function parseSceneBindings(bizType: string): TableBinding | null {
  const scene = scenes.value.find((s) => s.bizType === bizType)
  if (!scene?.tableBindings) return null
  try {
    const o = JSON.parse(scene.tableBindings)
    if (o && Array.isArray(o.tables)) return o as TableBinding
  } catch {
    /* 解析失败视作无绑定 */
  }
  return null
}

/**
 * 拉一张表的列元数据并<b>逐列展开</b>成字段池项。
 * <p>
 * 主表 / 子表走同一套：code 统一「表名.列名」，name 用列注释。
 * 这样左侧字段池里每张表都是「一个字段一个字段」带 ＋，与用户的配置直觉一致；
 * tableKind 只用于让设计器识别哪些表能当表格数据源，不影响字段本身。
 */
async function expandTableColumns(
  app: string,
  t: { table: string; label?: string | null },
  tableKind: PagePoolItem['tableKind']
): Promise<PagePoolItem[]> {
  const tlabel = t.label || t.table
  const out: PagePoolItem[] = []
  try {
    const cols = (await fetchEntityColumns(app, t.table)) || []
    for (const c of cols) {
      out.push({
        code: `${t.table}.${c.name}`,
        name: c.comment || c.name,
        source: 'TABLE',
        format: columnFormat(c.type),
        table: t.table,
        tableLabel: tlabel,
        tableKind
      })
    }
  } catch {
    /* 单表列元数据取不到不阻断：跳过该表，其余表照常可用 */
  }
  return out
}

/** 根据场景当前绑定，把各表列逐项注入「数据表字段 TABLE」字段池 */
async function refreshTableFieldPool() {
  const bizType = pageTarget.value?.bizType || ''
  const app = bindingAppCode.value
  const existing = parseSceneBindings(bizType)
  const items: PagePoolItem[] = []
  if (existing?.tables?.length && app) {
    for (const t of existing.tables) {
      // 只区分主体表 / 子表：BIZ_ROW（本次单据一行）与 FK_LIST（档案多行）运行时
      // values[表名] 都是行数组，均可作表格数据源；MAIN_ROW 是单行对象，不能当表格。
      const mode = t.mode || (t.main ? 'MAIN_ROW' : 'FK_LIST')
      const kind: PagePoolItem['tableKind'] = mode === 'MAIN_ROW' ? 'MAIN' : 'SUB'
      items.push(...(await expandTableColumns(app, t, kind)))
    }
  }
  tableFieldPool.value = items
}

async function openPage(record: ApprovalTemplate) {
  pageTarget.value = record
  pageForm.view = 'APPROVAL'
  pageForm.renderMode = 'SECTIONS'
  pageForm.config = ''
  try {
    const p = await requestPage(record.id)
    if (p) {
      pageForm.view = p.view || 'APPROVAL'
      pageForm.renderMode = p.renderMode || 'SECTIONS'
      pageForm.config = pretty(p.config)
    }
  } catch (e) {
    message.error((e as Error).message)
  }
  // 数据表字段池：绑定的配置入口在「业务场景」页，这里按场景最新绑定注入候选列
  try {
    await loadScenes() // 场景绑定可能刚在别处改过，先刷一次
    await refreshTableFieldPool()
  } catch {
    /* 绑定依赖 EHR 元数据，取不到不阻断页面配置 */
  }
  pageOpen.value = true
}

async function requestPage(id: string) {
  // 复用 detail 接口拿页面配置，避免再加一个单查端点
  const d = await getTemplate(id)
  return d.page
}

function pretty(raw?: string) {
  if (!raw?.trim()) return ''
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

async function savePageCfg() {
  if (pageForm.config.trim()) {
    try {
      JSON.parse(pageForm.config)
    } catch (e) {
      message.error('版式 JSON 不合法：' + (e as Error).message)
      return
    }
  }
  if (!pageTarget.value) return
  savingPage.value = true
  try {
    await savePage(pageTarget.value.id, {
      view: pageForm.view,
      renderMode: pageForm.renderMode,
      config: pageForm.config
    })
    message.success('页面配置已保存')
    pageOpen.value = false
  } catch (e) {
    message.error((e as Error).message)
  } finally {
    savingPage.value = false
  }
}

/* ---------------- 下拉数据源：业务场景 / 应用 ---------------- */

/** 业务场景下拉（bizType 从库里取；label 带业务名好认） */
const sceneOptions = computed(() =>
  scenes.value.map((s) => ({ value: s.bizType, label: `${s.bizName || s.bizType}（${s.bizType}）` }))
)

/** 应用下拉（启用中的应用，转自统一账号中心）；apps 的声明已提前到「列表」区 */
const appOptions = computed(() => apps.value.map((a) => ({ value: a.code, label: `${a.name}（${a.code}）` })))

async function loadApps() {
  try {
    apps.value = (await fetchApps()) || []
  } catch (e) {
    message.error((e as Error).message || '应用列表加载失败')
  }
}

/** 选了业务类型：业务名称 / 所属应用自动带出（可手改） */
function onScenePick(bizType: string) {
  const s = scenes.value.find((x) => x.bizType === bizType)
  if (s) {
    editForm.bizName = s.bizName || ''
    editForm.appCode = s.appCode || editForm.appCode
  }
}

onMounted(async () => {
  // 默认不选中任何应用：右侧展示全部模板，点左侧树才按应用过滤
  await Promise.all([loadAll(), loadApps()])
})
</script>

<style scoped>
.at-root {
  height: 100%;
  background: var(--color-background-primary, #fff);
}

.at-clear {
  margin-left: 10px;
  font-size: 12px;
  font-weight: 400;
}

.at-content {
  padding: 16px;
  /* 滚动只发生在表格面板内部（.ft-scroll），外层不再自己滚，避免横向滚动条随内容下移 */
  overflow: hidden;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
/* 空数据时让面板撑满内容区，配合 global.css 的 .empty-fill 让空态铺满 */
.at-content > .panel {
  flex: 1 1 auto;
  min-height: 0;
}
/* 滚动条固定：表格区独立纵横滚动，横向滚动条落在分页条上方；操作列走 ft-table 的 sticky right */
.approval-table-scroll {
  flex: 1 1 0%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.approval-table-scroll > .ant-table-wrapper {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
}
.approval-table-scroll :deep(.ant-spin-nested-loading),
.approval-table-scroll :deep(.ant-spin-container),
.approval-table-scroll :deep(.ant-table) {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
}
.list-pager {
  flex: 0 0 auto;
  display: flex;
  justify-content: flex-end;
  padding: 8px 14px;
  border-top: 1px solid var(--panel-border, #eef0f4);
  background: var(--panel-bg, #fff);
}

.muted {
  color: var(--muted);
}

.small {
  font-size: 12px;
}

.danger {
  color: #ff4d4f;
}

/* ---------- 编辑抽屉 ---------- */

.editor-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.card {
  background: var(--panel-bg);
  border: 1px solid var(--panel-border);
  border-radius: 8px;
  padding: 12px 14px;
}

.card-title {
  font-weight: 600;
  font-size: 13px;
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.compact :deep(.ant-form-item) {
  margin-bottom: 10px;
}

.compact :deep(.ant-form-item-label) {
  padding-bottom: 2px;
}

.compact :deep(.ant-form-item-label > label) {
  font-size: 12px;
  color: var(--muted);
}

.grid-3 {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0 12px;
}

.page-alert {
  margin-bottom: 12px;
}
</style>

<style scoped>
/* ---------- 选人弹窗 ---------- */
.picker {
  display: flex;
  gap: 12px;
  height: 420px;
}

.picker-left {
  width: 46%;
  border: 1px solid var(--panel-border);
  border-radius: 6px;
  padding: 8px;
  overflow: auto;
}

.picker-right {
  flex: 1;
  border: 1px solid var(--panel-border);
  border-radius: 6px;
  padding: 8px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.picker-search {
  margin-bottom: 8px;
}

.picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.user-list {
  flex: 1;
  overflow: auto;
}

.user-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.user-row:hover {
  background: rgba(124, 92, 255, 0.08);
}

.user-row.active {
  background: rgba(124, 92, 255, 0.16);
  color: #7c5cff;
}

.user-name {
  font-size: 13px;
}

.picker-tip {
  padding: 10px;
  line-height: 1.6;
}

.picker-footer {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
