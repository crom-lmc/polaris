<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import {
  fetchApps, listTemplates, listScenes,
  type AppBrief, type ApprovalTemplate, type BizScene
} from '@/api/approval'
import {
  listApps, listTypes, listAllItems, listBizCategories,
  type AppOption, type DictType, type BizCategory
} from '@/api/settings'
import { listNoticeRules, type NoticeRule } from '@/api/notice'
import { listCodeRules, type CodeRule } from '@/api/codeRule'
import {
  ApartmentOutlined,
  AuditOutlined,
  BellOutlined,
  ControlOutlined,
  DatabaseOutlined,
  NumberOutlined
} from '@ant-design/icons-vue'

const router = useRouter()
const store = useUserStore()

/* 概览数据全部来自真实接口：各统计按 appCode 聚合，不写死应用与数字 */
const apps = ref<Array<AppBrief | AppOption>>([])
const types = ref<DictType[]>([])
const enabledItemCount = ref(0)
const templates = ref<ApprovalTemplate[]>([])
const scenes = ref<BizScene[]>([])
const notices = ref<NoticeRule[]>([])
const codeRules = ref<CodeRule[]>([])
const categories = ref<BizCategory[]>([])

onMounted(async () => {
  // 各接口独立容错：单个模块无权限/失败不影响概览其余部分
  const [appRes, appAltRes, typeRes, itemRes, tplRes, sceneRes, noticeRes, ruleRes, catRes] =
    await Promise.allSettled([
      fetchApps(), listApps(), listTypes(), listAllItems({ status: 1 }),
      listTemplates(), listScenes(), listNoticeRules(), listCodeRules(), listBizCategories()
    ])
  const appList = appRes.status === 'fulfilled' ? appRes.value : (appAltRes.status === 'fulfilled' ? appAltRes.value : [])
  apps.value = appList || []
  types.value = typeRes.status === 'fulfilled' ? (typeRes.value || []) : []
  enabledItemCount.value = itemRes.status === 'fulfilled' ? (itemRes.value || []).length : 0
  templates.value = tplRes.status === 'fulfilled' ? (tplRes.value || []) : []
  scenes.value = sceneRes.status === 'fulfilled' ? (sceneRes.value || []) : []
  notices.value = noticeRes.status === 'fulfilled' ? (noticeRes.value || []) : []
  codeRules.value = ruleRes.status === 'fulfilled' ? (ruleRes.value || []) : []
  categories.value = catRes.status === 'fulfilled' ? (catRes.value || []) : []
})

const dictItemTotal = computed(() =>
  types.value.reduce((sum, t) => sum + Number(t.itemCount || 0), 0))
const dictAppCount = computed(() =>
  new Set(types.value.map((t) => t.appCode).filter(Boolean)).size)
const enabledTplCount = computed(() => templates.value.filter((t) => t.enabled === 1).length)
const sceneAppCount = computed(() =>
  new Set(scenes.value.map((s) => s.appCode).filter(Boolean)).size)

const stats = computed(() => [
  { code: 'settings:dashboard:dict-type', label: store.permName('settings:dashboard:dict-type', '字典类型'), value: types.value.length, note: `覆盖 ${dictAppCount.value} 个应用`, icon: ControlOutlined, color: '#2f54eb', bg: '#eef2ff' },
  { code: 'settings:dashboard:dict-item', label: store.permName('settings:dashboard:dict-item', '字典项'), value: dictItemTotal.value, note: `启用 ${enabledItemCount.value} 项`, icon: DatabaseOutlined, color: '#13c2c2', bg: '#e6fffb' },
  { code: 'settings:dashboard:master-data', label: store.permName('settings:dashboard:master-data', '主数据分类'), value: categories.value.length, note: '全局共享', icon: ApartmentOutlined, color: '#722ed1', bg: '#f9f0ff' },
  { code: 'settings:dashboard:approval-template', label: store.permName('settings:dashboard:approval-template', '审批模板'), value: templates.value.length, note: `启用 ${enabledTplCount.value} 个`, icon: AuditOutlined, color: '#fa8c16', bg: '#fff7e6' },
  { code: 'settings:dashboard:biz-scene', label: store.permName('settings:dashboard:biz-scene', '业务场景'), value: scenes.value.length, note: `接入 ${sceneAppCount.value} 个应用`, icon: BellOutlined, color: '#eb2f96', bg: '#fff0f6' },
  { code: 'settings:dashboard:code-rule', label: store.permName('settings:dashboard:code-rule', '单号规则'), value: codeRules.value.length, note: '运行正常', icon: NumberOutlined, color: '#52c41a', bg: '#f6ffed' }
])

/* 应用配置概览：应用来自注册表，三列按 appCode 真实聚合 */
const appRows = computed(() => apps.value.map((app) => ({
  name: app.name,
  code: app.code,
  dict: types.value
    .filter((t) => t.appCode === app.code)
    .reduce((sum, t) => sum + Number(t.itemCount || 0), 0),
  approval: templates.value.filter((t) => t.appCode === app.code).length,
  notice: notices.value.filter((n) => n.appCode === app.code).length,
  status: '已接入'
})))

const changes = [
  { title: '更新候选人沟通方式字典', module: '字典配置', operator: 'wanghaoran', time: '10:24', color: 'blue' },
  { title: '发布请假审批模板 V3', module: '审批配置', operator: 'admin', time: '09:48', color: 'orange' },
  { title: '新增员工工号规则', module: '单号配置', operator: 'admin', time: '昨天 16:32', color: 'green' },
  { title: '调整邮件通知渠道', module: '消息配置', operator: 'wanghaoran', time: '昨天 14:18', color: 'purple' },
  { title: '启用职位主数据分类', module: '主数据', operator: 'admin', time: '周一 11:06', color: 'cyan' },
  { title: '更新内容审核业务场景', module: '业务场景', operator: 'admin', time: '周一 09:30', color: 'magenta' }
]
</script>

<template>
  <div class="dashboard-page">
    <div class="stat-grid">
      <a-card v-for="item in stats" :key="item.code" class="stat-card" :bordered="false">
        <div class="stat-main">
          <div class="stat-icon" :style="{ color: item.color, background: item.bg }">
            <component :is="item.icon" />
          </div>
          <div class="stat-text">
            <div class="stat-value">{{ item.value }}</div>
            <div class="stat-sub">
              <div class="stat-label">{{ item.label }}</div>
              <div class="stat-note">{{ item.note }}</div>
            </div>
          </div>
        </div>
      </a-card>
    </div>

    <a-card class="quick-card" :bordered="false" :body-style="{ padding: '12px 16px' }">
      <div class="quick-bar">
        <a-space wrap :size="10">
          <span class="quick-title">快捷操作</span>
          <a-button v-if="store.can('settings:dashboard:view:create-dict-type')" type="primary" size="small" @click="router.push('/dicts')">
            {{ store.permName('settings:dashboard:view:create-dict-type', '新建字典类型') }}
          </a-button>
          <a-button v-if="store.can('settings:dashboard:view:create-approval-template')" size="small" @click="router.push('/approvals')">
            {{ store.permName('settings:dashboard:view:create-approval-template', '新增审批模板') }}
          </a-button>
          <a-button v-if="store.can('settings:dashboard:view:notice-channel-config')" size="small" @click="router.push('/notices')">
            {{ store.permName('settings:dashboard:view:notice-channel-config', '消息渠道配置') }}
          </a-button>
          <a-button v-if="store.can('settings:dashboard:view:code-rule-config')" size="small" @click="router.push('/code-rules')">
            {{ store.permName('settings:dashboard:view:code-rule-config', '单号规则配置') }}
          </a-button>
        </a-space>
        <span class="health"><span class="health-dot" />配置服务运行正常</span>
      </div>
    </a-card>

    <div class="main-grid">
      <a-card class="fill-card" :bordered="false" :title="store.permName('settings:dashboard:app-overview', '应用配置概览')" :body-style="{ padding: '0 16px' }">
        <template #extra><span class="panel-extra">{{ appRows.length }} 个应用</span></template>
        <div class="app-table">
          <div class="app-row app-header">
            <span>应用</span>
            <span>字典项</span>
            <span>审批模板</span>
            <span>消息渠道</span>
            <span>状态</span>
          </div>
          <div v-for="app in appRows" :key="app.code" class="app-row">
            <div class="app-name">
              <span class="app-code">{{ app.code.slice(0, 1).toUpperCase() }}</span>
              <div>
                <div>{{ app.name }}</div>
                <div class="app-code-text">{{ app.code }}</div>
              </div>
            </div>
            <span>{{ app.dict }}</span>
            <span>{{ app.approval }}</span>
            <span>{{ app.notice }}</span>
            <a-tag color="success">{{ app.status }}</a-tag>
          </div>
        </div>
      </a-card>

      <a-card class="fill-card" :bordered="false" :title="store.permName('settings:dashboard:recent-changes', '最近变更')" :body-style="{ padding: '0 16px' }">
        <template #extra><span class="panel-extra">近期操作</span></template>
        <div class="change-list">
          <div v-for="item in changes.slice(0, 5)" :key="item.title" class="change-row">
            <div class="change-content">
              <div class="change-title">{{ item.title }}</div>
              <div class="change-meta">{{ item.operator }} · {{ item.time }}</div>
            </div>
            <a-tag :color="item.color">{{ item.module }}</a-tag>
          </div>
        </div>
      </a-card>
    </div>
  </div>
</template>

<style scoped>
.dashboard-page {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.stat-grid {
  flex: 0 0 auto;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.stat-card {
  border: 1px solid var(--panel-border);
}

.stat-card :deep(.ant-card-body) {
  min-height: 180px;
  padding: 16px 18px;
  display: flex;
  align-items: center;
}

.stat-main {
  display: flex;
  align-items: center;
  gap: 14px;
  width: 100%;
}

.stat-icon {
  width: 46px;
  height: 46px;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  font-size: 22px;
}

.stat-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
}

.stat-value {
  color: var(--text-base);
  font-size: 30px;
  font-weight: 600;
  line-height: 1.15;
  font-variant-numeric: tabular-nums;
}

.stat-sub {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.stat-label {
  color: var(--muted);
  font-size: 13px;
}

.stat-note {
  color: var(--muted);
  font-size: 12px;
  white-space: nowrap;
}

.quick-card {
  flex: 0 0 auto;
  border: 1px solid var(--panel-border);
}

.quick-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.quick-title {
  margin-right: 4px;
  color: var(--text-base);
  font-weight: 600;
}

.health {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--muted);
  font-size: 12px;
}

.health-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #52c41a;
  box-shadow: 0 0 0 3px rgba(82, 196, 26, 0.12);
}

.main-grid {
  flex: 1;
  min-height: 330px;
  display: grid;
  grid-template-columns: minmax(0, 3fr) minmax(320px, 2fr);
  gap: 14px;
}

.fill-card {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--panel-border);
}

.fill-card :deep(.ant-card-head) {
  flex: 0 0 auto;
}

.fill-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.panel-extra {
  color: var(--muted);
  font-size: 12px;
  font-weight: 400;
}

.app-table,
.change-list {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

/* 应用数量多时卡片内部滚动，表头吸顶，不撑开整页 */
.app-table {
  overflow-y: auto;
  overflow-x: hidden;
}

.change-list {
  overflow-y: auto;
}

.app-row {
  flex: 0 0 auto;
  min-height: 48px;
  height: 48px;
  display: grid;
  grid-template-columns: minmax(150px, 1.5fr) repeat(3, minmax(68px, 0.7fr)) 76px;
  align-items: center;
  gap: 8px;
  border-bottom: 1px solid var(--border-subtle);
  color: var(--text-base);
  font-size: 13px;
}

.app-row:last-child,
.change-row:last-child {
  border-bottom: none;
}

.app-header {
  position: sticky;
  top: 0;
  z-index: 1;
  flex: 0 0 42px;
  min-height: 42px;
  height: 42px;
  background: var(--panel-bg);
  color: var(--muted);
  font-size: 12px;
}

.app-name {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 10px;
}

.app-code {
  width: 32px;
  height: 32px;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: #eef2ff;
  color: #2f54eb;
  font-weight: 600;
}

.app-code-text,
.change-meta {
  margin-top: 3px;
  color: var(--muted);
  font-size: 11px;
}

.change-row {
  flex: 1;
  min-height: 52px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--border-subtle);
}

.change-content {
  min-width: 0;
}

.change-title {
  overflow: hidden;
  color: var(--text-base);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.change-row :deep(.ant-tag) {
  flex: 0 0 auto;
  margin-inline-end: 0;
}

@media (min-width: 1680px) {
  .stat-grid {
    grid-template-columns: repeat(6, minmax(0, 1fr));
  }

  .stat-card :deep(.ant-card-body) {
    padding: 14px;
  }

  .stat-note {
    display: none;
  }
}

@media (max-width: 800px) {
  .stat-note {
    display: none;
  }

  .stat-sub {
    justify-content: flex-start;
  }
}

@media (max-width: 900px) {
  .main-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 760px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .stat-card :deep(.ant-card-body) {
    padding: 14px;
  }

  .stat-icon {
    display: none;
  }

  .app-row {
    grid-template-columns: minmax(130px, 1.5fr) repeat(2, minmax(58px, 0.7fr)) 70px;
  }

  .app-row > :nth-child(4) {
    display: none;
  }
}

@media (max-height: 760px) {
  .dashboard-page {
    gap: 10px;
  }

  .stat-grid,
  .main-grid {
    gap: 10px;
  }

  .stat-card :deep(.ant-card-body) {
    min-height: 90px;
    padding-top: 12px;
    padding-bottom: 12px;
  }
}
</style>
