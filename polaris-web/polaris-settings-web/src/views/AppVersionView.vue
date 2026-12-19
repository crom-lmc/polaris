<template>
  <div class="page-container app-version-page">
    <div class="page-root">
      <section class="panel ft-grow">
        <div class="panel-head ft-head">
          <span>
            App 版本
            <span class="muted head-sub">· 上传后为草稿，点击「上线」才推送给 App 开屏强制更新；同一时间仅一个上线版本</span>
          </span>
          <a-space :size="8">
            <a-button @click="load">刷新</a-button>
            <a-button v-if="canManage" type="primary" @click="openUpload">
              {{ store.permName('settings:appversion:manage', '上传新版本') }}
            </a-button>
          </a-space>
        </div>

        <div class="panel-body table-body version-scroll ft-table" v-top-scrollbar
             :class="{ 'empty-fill': !loading && !rows.length }"
             style="--ft-min-width: 1340px">
          <a-table
            :columns="columns"
            :data-source="rows"
            :loading="loading"
            row-key="id"
            size="small"
            :pagination="false"
            :class="{ 'tbl-empty-mode': !loading && !rows.length }"
          >
            <template #emptyText>
              <div class="tbl-empty"><a-empty v-if="!loading" description="尚未上传 App 版本，开屏检测将直接放行" /></div>
            </template>
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'version'">
                <span class="version-name">{{ record.versionName || '-' }}</span>
                <span v-if="record.active === 1" class="active-tag">生效</span>
              </template>
              <template v-else-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ statusText(record.status) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'versionCode'">{{ record.versionCode }}</template>
              <template v-else-if="column.key === 'apk'">
                <a-tooltip :title="record.apkName">
                  <span class="cell-ellipsis apk-name">{{ record.apkName || '-' }}</span>
                </a-tooltip>
              </template>
              <template v-else-if="column.key === 'apkSize'">{{ formatSize(record.apkSize) }}</template>
              <template v-else-if="column.key === 'uploader'">{{ record.uploaderName || '-' }}</template>
              <template v-else-if="column.key === 'createdAt'">{{ formatTime(record.createdAt || record.updatedAt) }}</template>
              <template v-else-if="column.key === 'changeLog'">
                <a-tooltip :title="record.changeLog" v-if="record.changeLog">
                  <span class="cell-ellipsis">{{ record.changeLog }}</span>
                </a-tooltip>
                <span v-else class="muted">-</span>
              </template>
              <template v-else-if="column.key === 'action'">
                <a-space :size="10" class="action-links">
                  <a v-if="canLaunch && record.status !== 'ONLINE'" @click="confirmLaunch(record)">
                    {{ store.permName('settings:appversion:launch', '上线') }}
                  </a>
                  <a v-if="record.status === 'ONLINE' && record.downloadUrl" :href="record.downloadUrl" target="_blank">下载</a>
                  <span v-if="!canLaunch && record.status !== 'ONLINE'" class="muted">-</span>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>

        <div class="table-pagination">
          <a-pagination
            v-model:current="pageNum"
            v-model:page-size="pageSize"
            :total="total"
            :page-size-options="['10', '20', '50', '100']"
            :show-total="(n: number) => `共 ${n} 条`"
            show-size-changer
            size="small"
            @change="load"
            @show-size-change="onPageSizeChange"
          />
        </div>
      </section>
    </div>

    <a-modal
      v-model:open="uploadOpen"
      title="上传新版本（草稿）"
      :width="520"
      :confirm-loading="saving"
      centered
      @ok="submitUpload"
    >
      <a-form ref="formRef" :model="form" layout="vertical">
        <a-form-item label="版本号" name="versionName" :rules="[{ required: true, message: '请填写版本号' }]">
          <a-input v-model:value="form.versionName" placeholder="如 1.2.0" />
        </a-form-item>
        <a-form-item label="构建号" name="versionCode" :rules="[{ required: true, message: '请填写构建号' }]">
          <a-input-number v-model:value="form.versionCode" :min="1" :max="2147483647" style="width: 100%" />
        </a-form-item>
        <a-form-item label="更新说明" name="changeLog">
          <a-textarea v-model:value="form.changeLog" :rows="4" placeholder="展示在 App 强制更新弹窗" />
        </a-form-item>
        <!-- 用 submitUpload 里的 apkFile 手动校验兜底，不走 form 的 name 校验：
             apkFile 是独立 ref，不在 form model 里，配 name+required 会导致选了文件也校验失败 -->
        <a-form-item label="APK 文件">
          <input ref="fileInput" type="file" accept=".apk" class="apk-input" @change="onFileChange" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'

import {
  fetchAppVersionPage,
  launchAppVersion,
  uploadAppVersion,
  type AppVersionInfo,
} from '@/api/settings'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const canManage = computed(() => store.can('settings:appversion:manage'))
const canLaunch = computed(() => store.can('settings:appversion:launch'))

const loading = ref(false)
const saving = ref(false)
const rows = ref<AppVersionInfo[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)

const statusMap: Record<string, { text: string; color: string }> = {
  DRAFT: { text: '草稿', color: 'default' },
  ONLINE: { text: '已上线', color: 'green' },
  OFFLINE: { text: '已下线', color: 'red' },
}
function statusText(s?: AppVersionInfo['status']): string {
  return statusMap[s || 'DRAFT']?.text || s || '-'
}
function statusColor(s?: AppVersionInfo['status']): string {
  return statusMap[s || 'DRAFT']?.color || 'default'
}

const columns = [
  { title: '版本号', key: 'version', dataIndex: 'versionName', width: 140 },
  { title: '构建号', key: 'versionCode', dataIndex: 'versionCode', width: 90 },
  { title: '状态', key: 'status', width: 100 },
  { title: '应用名', key: 'apk', dataIndex: 'apkName', width: 160 },
  { title: '安装包大小', key: 'apkSize', dataIndex: 'apkSize', width: 110 },
  { title: '上传人', key: 'uploader', dataIndex: 'uploaderName', width: 110 },
  { title: '发布时间', key: 'createdAt', width: 160 },
  { title: '更新说明', key: 'changeLog', width: 360 },
  { title: '操作', key: 'action', width: 110, class: 'action-col' },
]

const uploadOpen = ref(false)
const formRef = ref<FormInstance>()
const fileInput = ref<HTMLInputElement>()
const apkFile = ref<File | null>(null)
const form = reactive({ versionName: '', versionCode: undefined as number | undefined, changeLog: '' })

function formatSize(bytes?: number | null): string {
  if (!bytes) return '-'
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatTime(v?: string | null): string {
  if (!v) return '-'
  return String(v).replace('T', ' ').slice(0, 19)
}

async function load() {
  loading.value = true
  try {
    const page = await fetchAppVersionPage(pageNum.value, pageSize.value)
    rows.value = page?.records || []
    total.value = page?.total || 0
  } finally {
    loading.value = false
  }
}

function onPageSizeChange() {
  pageNum.value = 1
  load()
}

function openUpload() {
  // 以当前上线版本为基线预填（草稿不作为基线，避免版本号倒退被后端拒绝）
  const active = rows.value.find((r) => r.status === 'ONLINE' || r.active === 1)
  form.versionName = active?.versionName || ''
  form.versionCode = active ? active.versionCode + 1 : undefined
  form.changeLog = ''
  apkFile.value = null
  if (fileInput.value) fileInput.value.value = ''
  uploadOpen.value = true
}

function onFileChange(e: Event) {
  apkFile.value = (e.target as HTMLInputElement).files?.[0] || null
}

async function submitUpload() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  if (!apkFile.value) {
    message.warning('请选择 APK 文件')
    return
  }
  const file = apkFile.value
  saving.value = true
  try {
    const data = new FormData()
    data.append('versionName', form.versionName.trim())
    data.append('versionCode', String(form.versionCode))
    data.append('changeLog', form.changeLog)
    data.append('apk', file, file.name)
    await uploadAppVersion(data)
    uploadOpen.value = false
    message.success('已上传为草稿，点击操作列「上线」后才会推送给 App')
    // 上传后回到第一页，确保新草稿（最新）可见
    pageNum.value = 1
    await load()
  } finally {
    saving.value = false
  }
}

function confirmLaunch(record: AppVersionInfo) {
  Modal.confirm({
    title: `上线版本 ${record.versionName}？`,
    content: '上线后所有用户开屏将强制更新到此版本，当前已上线版本会自动转为已下线。',
    centered: true,
    onOk: async () => {
      await launchAppVersion(record.id)
      message.success('已上线，所有用户开屏将强制更新到此版本')
      await load()
    },
  })
}

onMounted(load)
</script>

<style scoped>
/* 受控高度：与 EmbedPointView 同范式。没有这个基准，ft-grow / empty-fill 的
   flex:1 + 100% 链会塌成内容自然高度，空态挤在表头下、下方留白。 */
.app-version-page {
  height: calc(100vh - 96px);
  max-height: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}
.page-root { flex: 1 1 0%; min-height: 0; display: flex; flex-direction: column; }
/* 空态铺满三件套第③环：表格容器链每层都要 display:flex + flex-direction:column，
   否则 flex:1 对未设 flex 容器的子元素无效，链在 wrapper 处断开、空态挤在表头下。
   与 EmbedPointView 同范式；global.css 的 .empty-fill / .tbl-empty-mode 提供其余环节。 */
.panel-body.table-body.version-scroll {
  flex: 1 1 0%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.version-scroll > .ant-table-wrapper {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
}
.version-scroll :deep(.ant-spin-nested-loading),
.version-scroll :deep(.ant-spin-container),
.version-scroll :deep(.ant-table) {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
}
.version-name { font-weight: 600; }
.active-tag {
  margin-left: 8px;
  padding: 0 6px;
  font-size: 11px;
  color: #389e0d;
  background: #f6ffed;
  border: 1px solid #b7eb8f;
  border-radius: 10px;
}
.head-sub { font-weight: 400; }
.action-links { flex-wrap: nowrap; }
.action-links > * { flex: 0 0 auto; white-space: nowrap; }
.version-scroll :deep(.action-col) { white-space: nowrap; }
.cell-ellipsis { display: inline-block; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: bottom; }
/* 应用名列固定 160px，文字限 150px；更新说明列自适应占满剩余宽度，不锁 150px */
.version-scroll :deep(.ant-table-cell .apk-name) { max-width: 150px; }
/* 列宽强制生效：AntDV 给 table 内联了 style="table-layout:auto"，auto 下 changeLog
   长文本会撑开整表、其余列压成竖排；用 !important 覆盖内联样式切 fixed，
   让上面各列 width 严格生效，超长文本交给 cell-ellipsis 省略。 */
.version-scroll :deep(.ant-table table) { table-layout: fixed !important; }
.table-pagination {
  flex: 0 0 auto;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  padding: 10px 14px;
  border-top: 1px solid var(--panel-border, var(--header-border));
  background: var(--panel-bg, var(--header-bg));
}
.apk-input { display: block; width: 100%; padding: 8px 0; font-size: 13px; color: var(--text-1b); }
</style>
