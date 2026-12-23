<script setup lang="ts">
import { useUserStore } from '@/stores/user'
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import {
  pageDemoBookings,
  updateDemoBookingStatus,
  type DemoBookingItem
} from '@/api/cms'

const store = useUserStore()

const TOPIC_LABELS: Record<string, string> = {
  all: '整体平台概览',
  hr: '人事自助与考勤工资条',
  finance: '合同、财务与资产闭环',
  mobile: '移动 App 与消息推送',
  openapi: '开放平台与 IT 集成',
  custom: '客制化定制与业务域扩展'
}

const STATUS_OPTIONS = [
  { label: '待联系', value: 0 },
  { label: '已联系', value: 1 },
  { label: '已关闭', value: 2 }
]

const columns = [
  { title: '单位名称', dataIndex: 'company', key: 'company', width: 200 },
  { title: '联系人与方式', dataIndex: 'contact', key: 'contact', width: 180 },
  { title: '关注场景', key: 'topic', width: 180 },
  { title: '补充说明', key: 'note' },
  { title: '来源', key: 'source', width: 100 },
  { title: '提交时间', dataIndex: 'createdAt', key: 'createdAt', width: 165 },
  { title: '状态', key: 'status', width: 100 },
  { title: '操作', key: 'action', width: 130 }
]

const loading = ref(false)
const list = ref<DemoBookingItem[]>([])
const total = ref(0)
const query = reactive<{ keyword: string; status?: number; page: number; size: number }>({
  keyword: '',
  status: undefined,
  page: 1,
  size: 10
})

const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`
})

onMounted(load)

async function load() {
  loading.value = true
  try {
    const res = await pageDemoBookings({
      keyword: query.keyword.trim() || undefined,
      status: query.status,
      page: query.page,
      size: query.size
    })
    list.value = res?.list || []
    total.value = res?.total ?? 0
    pagination.current = query.page
    pagination.pageSize = query.size
    pagination.total = total.value
  } catch (e: any) {
    message.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function onTableChange(pag: any) {
  query.page = pag?.current || 1
  query.size = pag?.pageSize || query.size
  void load()
}

function search() {
  query.page = 1
  void load()
}

async function changeStatus(row: DemoBookingItem, status: number) {
  if (!row?.id || status === row.status) return
  try {
    await updateDemoBookingStatus(row.id, status)
    message.success('跟进状态已更新')
    await load()
  } catch (e: any) {
    message.error(e?.message || '更新失败')
  }
}

function statusLabel(status: number | undefined) {
  return STATUS_OPTIONS.find((s) => s.value === status)?.label || '待联系'
}
</script>

<template>
  <div class="ft-page">
    <div class="toolbar ft-head">
      <div class="filters">
        <a-input
          v-model:value="query.keyword"
          allow-clear
          placeholder="搜索单位、联系人或补充说明"
          style="width: 260px"
          @press-enter="search"
        />
        <a-select
          v-model:value="query.status"
          :options="[{ label: '全部状态', value: undefined }, ...STATUS_OPTIONS]"
          style="width: 120px"
          @change="search"
        />
        <a-button type="primary" @click="search">查询</a-button>
        <a-button @click="load">{{ store.permName('demo:booking:view', '刷新') }}</a-button>
      </div>
      <div class="hint">推广平台「预约演示」提交的线索，状态跟进仅内容管理员可操作</div>
    </div>

    <section class="ft-scroll ft-bottom">
      <a-table
        class="ft-table"
        :columns="columns"
        :data-source="list"
        :loading="loading"
        row-key="id"
        :pagination="pagination"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'topic'">
            {{ TOPIC_LABELS[record.topic] || record.topic || '—' }}
          </template>
          <template v-else-if="column.key === 'note'">
            <a-tooltip v-if="record.note" :title="record.note">
              <div class="note cell-ellipsis">{{ record.note }}</div>
            </a-tooltip>
            <span v-else>—</span>
          </template>
          <template v-else-if="column.key === 'source'">
            {{ record.source === 'landing' ? '推广平台' : record.source || '—' }}
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="record.status === 1 ? 'green' : record.status === 2 ? 'default' : 'gold'">
              {{ statusLabel(record.status) }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-select
              v-if="store.can('demo:booking:manage')"
              :value="record.status"
              :options="STATUS_OPTIONS"
              size="small"
              style="width: 96px"
              @change="(v: number) => changeStatus(record, v)"
            />
            <span v-else class="readonly">—</span>
          </template>
        </template>
      </a-table>
    </section>
  </div>
</template>

<style scoped>
.ft-page {
  --ft-min-width: 1100px;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}
.filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.hint {
  font-size: 13px;
  color: var(--muted);
}
.note {
  max-width: 280px;
  font-size: 12px;
}
.readonly {
  color: var(--muted);
}
</style>
