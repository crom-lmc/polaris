<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="常用审批语" :show-back="true" />
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.key"
        class="tab"
        :class="{ active: activeTab === t.key }"
        @tap="activeTab = t.key"
      >{{ t.label }}</view>
    </view>
    <scroll-view scroll-y class="body">
      <view v-if="list.length" class="card">
        <view v-for="o in list" :key="o.id" class="item" @tap="openEdit(o)">
          <view class="item-top">
            <text class="item-content">{{ o.content }}</text>
            <text class="order">{{ o.sort || 0 }}</text>
          </view>
          <text class="scope">{{ o.appCode ? `应用：${appName(o.appCode)}` : '全局' }}</text>
        </view>
      </view>
      <view v-else class="empty">暂无{{ activeTab === 'APPROVE' ? '通过' : '驳回' }}常用语</view>
      <view v-if="canManage" class="add-btn" @tap="openCreate">＋ 新增常用语</view>
      <view class="foot-space"></view>
    </scroll-view>

    <view v-if="formOpen" class="mask" @tap.self="formOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">{{ editing ? '编辑常用语' : '新增常用语' }}</text>
          <text class="sheet-close" @tap.stop="formOpen = false">×</text>
        </view>
        <view class="sheet-body">
          <view class="field">
            <text class="label">分组</text>
            <view class="static-box">{{ activeTab === 'APPROVE' ? '通过意见' : '驳回意见' }}</view>
          </view>
          <view class="field">
            <text class="label">归属应用（可空=全局）</text>
            <picker :range="appLabels" :value="appIndex" @change="onApp">
              <view class="input-box tap"><text class="input-text">{{ appLabels[appIndex] }}</text></view>
            </picker>
          </view>
          <view class="field">
            <text class="label">意见内容 <text class="req">*</text></text>
            <textarea class="textarea" v-model="form.content" placeholder="输入常用审批意见" :maxlength="200" />
          </view>
          <view class="field">
            <text class="label">排序（数字小的在前）</text>
            <input class="input-box" type="number" v-model="sortText" placeholder="0" />
          </view>
        </view>
        <view class="sheet-foot">
          <text v-if="editing && canManage" class="btn danger" @tap="remove">删除</text>
          <text class="btn cancel" @tap="formOpen = false">取消</text>
          <text class="btn primary" :class="{ disabled: saving }" @tap="save">{{ saving ? '保存中…' : '保存' }}</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import {
  fetchOpinions, saveOpinionConfig, deleteOpinionConfig, fetchApprovalApps, APPROVAL_CFG_PERM,
  type ApprovalOpinionConfig, type AppBrief,
} from '@/services/business-api'
import { isElementVisible, elementName } from '@/core/authz/element-access'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

const tabs = [
  { key: 'APPROVE' as const, label: '通过意见' },
  { key: 'REJECT' as const, label: '驳回意见' },
]
const activeTab = ref<'APPROVE' | 'REJECT'>('APPROVE')
const canManage = computed(() => isElementVisible(APPROVAL_CFG_PERM.opinionManage))
const rows = ref<ApprovalOpinionConfig[]>([])
const apps = ref<AppBrief[]>([])
const appLabels = computed(() => ['全局', ...apps.value.map((a) => a.name)])
const appIndex = ref(0)

const list = computed(() => rows.value
  .filter((o) => o.groupType === activeTab.value)
  .slice()
  .sort((a, b) => (a.sort || 0) - (b.sort || 0)))

function appName(code: string) { return apps.value.find((a) => a.code === code)?.name || code }

async function load() {
  rows.value = await fetchOpinions()
}
onShow(() => { void load() })
onLoad(() => {
  void fetchApprovalApps().then((a) => { apps.value = a }).catch(() => {})
})

const formOpen = ref(false)
const editing = ref(false)
const saving = ref(false)
const form = ref<ApprovalOpinionConfig>({ groupType: 'APPROVE', content: '', appCode: null, sort: 0 })
const sortText = ref('0')

function openCreate() {
  if (!canManage.value) return
  editing.value = false
  form.value = { groupType: activeTab.value, content: '', appCode: null, sort: 0 }
  sortText.value = '0'
  appIndex.value = 0
  formOpen.value = true
}
function openEdit(o: ApprovalOpinionConfig) {
  if (!canManage.value) return
  editing.value = true
  form.value = { ...o }
  sortText.value = String(o.sort || 0)
  appIndex.value = o.appCode ? Math.max(0, apps.value.findIndex((a) => a.code === o.appCode)) : 0
  formOpen.value = true
}
function onApp(e: any) {
  appIndex.value = Number(e.detail.value)
  form.value.appCode = appIndex.value === 0 ? null : apps.value[appIndex.value - 1].code
}

async function save() {
  if (!canManage.value) return
  const content = form.value.content.trim()
  if (!content) { uni.showToast({ title: '意见内容必填', icon: 'none' }); return }
  form.value.content = content
  form.value.groupType = activeTab.value
  form.value.sort = Number(sortText.value) || 0
  saving.value = true
  try {
    await saveOpinionConfig(form.value)
    uni.showToast({ title: '已保存', icon: 'none' })
    formOpen.value = false
    await load()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '保存失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

function remove() {
  if (!canManage.value || !form.value.id) return
  uni.showModal({
    title: '删除常用语', content: '确认删除这条常用语？',
    success: async (res) => {
      if (!res.confirm) return
      try { await deleteOpinionConfig(form.value.id!); formOpen.value = false; await load() }
      catch { uni.showToast({ title: '删除失败', icon: 'none' }) }
    },
  })
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; height: 100vh; background: var(--bg-page); }
.tabs { display: flex; gap: 16rpx; padding: 16rpx 28rpx; background: var(--bg-card); border-bottom: 2rpx solid var(--line); }
.tab { flex: 1; display: flex; align-items: center; justify-content: center; text-align: center; font-size: 28rpx; color: var(--text-5); padding: 10rpx 0; border-radius: 16rpx; position: relative; }
.tab.active { background: var(--tint-brand); color: var(--primary); font-weight: 600; }
.tab.active::after { display: none; content: ''; position: absolute; left: 25%; right: 25%; bottom: 0; height: 4rpx; background: var(--primary); border-radius: 2rpx; }
.body { flex: 1; padding: 24rpx; }
.card { background: var(--bg-card); border-radius: 28rpx; overflow: hidden; }
.item { padding: 24rpx; border-bottom: 1rpx solid var(--line); }
.item:last-child { border-bottom: none; }
.item-top { display: flex; align-items: center; justify-content: space-between; }
.item-content { font-size: 28rpx; color: var(--text-1); flex: 1; }
.order { font-size: 24rpx; color: var(--text-5); margin-left: 20rpx; }
.scope { display: block; font-size: 24rpx; color: var(--text-5); margin-top: 12rpx; }
.empty { font-size: 26rpx; color: var(--text-5); text-align: center; padding: 80rpx 0; }
.add-btn { margin-top: 28rpx; text-align: center; font-size: 28rpx; color: var(--primary); border: 2rpx dashed var(--line); border-radius: 20rpx; padding: 26rpx; }
.foot-space { height: 40rpx; }

.mask { position: fixed; inset: 0; background: rgba(0,0,0,0.45); display: flex; align-items: flex-end; z-index: 100; }
.sheet { width: 100%; max-height: 88vh; background: var(--bg-card); border-radius: 24rpx 24rpx 0 0; display: flex; flex-direction: column; }
.sheet-head { display: flex; align-items: center; justify-content: space-between; padding: 28rpx 32rpx; border-bottom: 1rpx solid var(--line); }
.sheet-title { font-size: 34rpx; font-weight: 600; color: var(--text-1); }
.sheet-close { font-size: 44rpx; color: var(--text-5); line-height: 1; }
.sheet-body { padding: 24rpx 32rpx; }
.field { margin-bottom: 24rpx; }
.label { display: block; font-size: 26rpx; color: var(--text-2); margin-bottom: 12rpx; }
.req { color: var(--danger, var(--danger)); }
.static-box { height: 76rpx; background: var(--bg-soft); border-radius: var(--radius-btn); padding: 0 24rpx; font-size: 28rpx; color: var(--text-3); display: flex; align-items: center; }
.input-box { height: 76rpx; background: var(--bg-soft); border-radius: var(--radius-btn); padding: 0 24rpx; font-size: 28rpx; color: var(--text-1); display: flex; align-items: center; }
.input-box.tap { justify-content: space-between; }
.input-text { color: var(--text-1); }
.textarea { width: 100%; min-height: 160rpx; background: var(--bg-soft); border-radius: var(--radius-btn); padding: 20rpx; font-size: 28rpx; color: var(--text-1); box-sizing: border-box; }
.sheet-foot { display: flex; gap: 16rpx; padding: 24rpx 32rpx; border-top: 1rpx solid var(--line); }
.btn { flex: 1; text-align: center; font-size: 28rpx; padding: 0 32rpx; height: 88rpx; border-radius: 12rpx;  display: flex; align-items: center; justify-content: center; }
.btn.cancel { color: var(--text-2); background: var(--bg-soft); }
.btn.primary { color: var(--on-accent); background: var(--primary); }
.btn.danger { color: var(--danger, var(--danger)); background: var(--bg-soft); }
.btn.disabled { opacity: 0.6; }
</style>
