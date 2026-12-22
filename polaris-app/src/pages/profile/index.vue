<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="个人信息" />
    <view class="hero">
      <view class="glow"></view>
      <view class="hero-inner">
        <AppAvatar class="hero-avatar" :avatar-url="avatarUrl" :seed="account.id || account.username || ''" :size="112" />
        <view class="hero-meta">
          <text class="hero-title">{{ account.nickname || '北极星用户' }}</text>
          <text class="hero-sub">{{ account.username || '—' }}</text>
        </view>
      </view>
    </view>

    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state">{{ error }} · <text class="retry" @tap="load">重试</text></view>
    <template v-else>
      <view class="card">
        <view class="card-title">头像设置</view>
        <view class="avatar-preview-row">
          <AppAvatar :avatar-url="avatarUrl" :seed="account.id || account.username || ''" :size="88" />
          <text class="avatar-tip">选一个卡通头像，或自行上传；设置后全端同步</text>
        </view>
        <view class="builtin-grid">
          <view
            v-for="n in 8"
            :key="n"
            class="builtin-item"
            :class="{ active: avatarUrl === `builtin:${n}` }"
            @tap="chooseBuiltin(n)"
          >
            <AppAvatar :avatar-url="`builtin:${n}`" :size="64" />
          </view>
        </view>
        <view class="avatar-actions">
          <text class="avatar-btn" @tap="pickAvatar">自行上传</text>
          <text v-if="avatarUrl" class="avatar-btn ghost" @tap="clearAvatar">移除头像</text>
        </view>
      </view>

      <view class="card">
        <view class="card-title">基本信息</view>
        <view v-for="row in basicRows" :key="row.label" class="kv">
          <text class="k">{{ row.label }}</text>
          <text class="v" :class="{ ph: !row.value }">{{ row.value || '—' }}</text>
        </view>
      </view>

      <view class="card">
        <view class="card-title">账号信息</view>
        <view v-for="row in accountRows" :key="row.label" class="kv">
          <text class="k">{{ row.label }}</text>
          <text class="v" :class="{ ph: !row.value }">{{ row.value || '—' }}</text>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import AppAvatar from '@/components/AppAvatar.vue'
import { getAccountAvatar } from '@/auth/auth'
import {
  fetchCurrentAccount, updateAccountAvatar, uploadAccountAvatar, type CurrentAccount,
} from '@/services/business-api'
import { pickImages } from '@/services/file-picker'

const account = ref<CurrentAccount>({})
const loading = ref(true)
const error = ref('')

function load() {
  loading.value = true
  error.value = ''
  void fetchCurrentAccount()
    .then((me) => { account.value = me || {} })
    .catch(() => { error.value = '个人信息加载失败' })
    .finally(() => { loading.value = false })
}

onShow(load)

/** 账号中心统一头像：账号接口实时值优先，JWT claim 兜底 */
const avatarUrl = computed(() => account.value.avatarUrl || getAccountAvatar() || '')

async function saveAvatar(value: string) {
  uni.showLoading({ title: '保存中' })
  try {
    await updateAccountAvatar(value)
    await load()
    uni.showToast({ title: '头像已更新', icon: 'success' })
  } catch {
    uni.showToast({ title: '保存失败', icon: 'none' })
  } finally {
    uni.hideLoading()
  }
}

function chooseBuiltin(n: number) {
  const value = `builtin:${n}`
  if (value === avatarUrl.value) return
  void saveAvatar(value)
}

async function pickAvatar() {
  try {
    const files = await pickImages(1)
    const file = files[0]
    if (!file) return
    uni.showLoading({ title: '上传中' })
    const url = await uploadAccountAvatar(file)
    await updateAccountAvatar(url)
    uni.hideLoading()
    await load()
    uni.showToast({ title: '头像已更新', icon: 'success' })
  } catch {
    uni.hideLoading()
    uni.showToast({ title: '上传失败', icon: 'none' })
  }
}

function clearAvatar() {
  void saveAvatar('')
}

const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: '超级管理员',
  EMPLOYEE_SELF: '员工自助',
  DEPT_LEADER: '部门负责人',
  EHR_ADMIN: '人事管理员',
  EHR_STAFF: '人事专员',
  EHR_USER: '人事用户',
  FINANCE_ADMIN: '财务管理员',
  FINANCE_STAFF: '财务专员',
  FINANCE_USER: '财务用户',
  ASSET_ADMIN: '资产管理员',
  ASSET_STAFF: '资产专员',
  ASSET_USER: '资产用户',
  AUDIT_ADMIN: '审计管理员',
  AUDIT_STAFF: '审计专员',
  AUDIT_USER: '审计用户',
  CMS_ADMIN: '内容管理员',
  CMS_STAFF: '内容运营专员',
  CMS_USER: '内容用户',
  CONTRACT_ADMIN: '合同管理员',
  CONTRACT_STAFF: '合同专员',
  CONTRACT_USER: '合同用户',
  FILE_ADMIN: '存储管理员',
  FILE_STAFF: '存储专员',
  FILE_USER: '存储用户',
  FORUM_ADMIN: '社区管理员',
  FORUM_STAFF: '社区运营专员',
  FORUM_USER: '社区用户',
  JOB_ADMIN: '调度管理员',
  JOB_STAFF: '调度专员',
  JOB_USER: '调度用户',
  MEETING_ADMIN: '会议管理员',
  MEETING_STAFF: '会议专员',
  MEETING_USER: '会议用户',
  OPENAPI_ADMIN: '接口管理员',
  OPENAPI_STAFF: '接口专员',
  OPENAPI_USER: '接口用户',
  SERVICE_ADMIN: '服务台管理员',
  SERVICE_STAFF: '服务台专员',
  SERVICE_USER: '服务台用户',
  SETTINGS_ADMIN: '配置管理员',
  SETTINGS_STAFF: '配置专员',
  SETTINGS_USER: '配置用户',
  WIKI_ADMIN: '知识库管理员',
  WIKI_STAFF: '知识库专员',
  WIKI_USER: '知识库用户',
}
const SOURCE_LABELS: Record<string, string> = {
  local: '本地账号',
  ehr: '人事系统同步',
}

function fmtTime(s?: string): string {
  return s ? String(s).replace('T', ' ').slice(0, 19) : ''
}

function rolesText(roles?: string[]): string {
  if (!roles || !roles.length) return ''
  const labels = roles.map((r) => ROLE_LABELS[r] || '其他角色')
  return [...new Set(labels)].join('、')
}

interface Row { label: string; value: string }

const basicRows = computed<Row[]>(() => [
  { label: '姓名', value: account.value.nickname || '' },
  { label: '登录账号', value: account.value.username || '' },
  { label: '邮箱', value: account.value.email || '' },
  { label: '手机号', value: account.value.phone || '' },
])

const accountRows = computed<Row[]>(() => [
  { label: '账号状态', value: account.value.statusDesc || '' },
  { label: '账号来源', value: SOURCE_LABELS[account.value.source || ''] || account.value.source || '' },
  { label: '角色', value: rolesText(account.value.roles) },
  { label: '数据权限组织', value: account.value.dataScopeOrgCode || '' },
  { label: '创建时间', value: fmtTime(account.value.createdAt) },
  { label: '最近登录', value: fmtTime(account.value.lastLoginAt) },
])

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.hero {
  position: relative; overflow: hidden;
  background:linear-gradient(120deg, var(--primary) 0%, #1d39c4 55%, #16309e 100%);
  padding: 56rpx 40rpx 96rpx; color:#fff;
}
.glow {
  position: absolute; border-radius:50%; pointer-events: none;
  width: 420rpx; height: 420rpx; right: -120rpx; top: -180rpx;
  background:radial-gradient(circle, rgba(255, 255, 255, 0.18) 0%, rgba(255, 255, 255, 0) 70%);
}
.hero-inner { position: relative; display: flex; align-items: center; }
.hero-avatar {
  flex-shrink: 0;
  border:3rpx solid rgba(255, 255, 255, 0.7);
  box-shadow: 0 0 0 8rpx rgba(255, 255, 255, 0.08);
}
.hero-meta { display: flex; flex-direction: column; margin-left: 30rpx; flex: 1; min-width: 0; }
.hero-title { font-size: 34rpx; font-weight: 600; letter-spacing: 1rpx; }
.hero-sub { font-size: 24rpx; opacity: 0.85; margin-top: 10rpx; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx;
  font-size: 26rpx; color:var(--text-5);
}
.retry { color:var(--primary); }
.card {
  background:var(--bg-card); margin: 24rpx 28rpx; border-radius:var(--radius-card);
  padding: 8rpx 28rpx 20rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.card-title { font-size: 26rpx; font-weight: 600; color:var(--text-1); padding: 20rpx 0 8rpx; }
.avatar-preview-row { display:flex; align-items:center; gap:20rpx; padding: 12rpx 0 20rpx; }
.avatar-tip { font-size: 24rpx; color:var(--text-5); line-height:1.5; }
.builtin-grid { display:flex; flex-wrap:wrap; gap:16rpx; padding-bottom: 8rpx; }
.builtin-item { padding:6rpx; border:4rpx solid transparent; border-radius:50%; }
.builtin-item.active { border-color:var(--primary); }
.avatar-actions { display:flex; gap:24rpx; padding: 20rpx 0 8rpx; }
.avatar-btn { font-size:26rpx; color:#fff; background:var(--primary); padding:14rpx 32rpx; border-radius:32rpx; }
.avatar-btn.ghost { color:var(--text-2); background:var(--bg-page); }
.kv { display: flex; align-items: center; gap: 20rpx; padding: 20rpx 0; border-bottom:2rpx solid var(--line); }
.kv:last-child { border-bottom:none; }
.k { width: 200rpx; flex-shrink: 0; font-size: 26rpx; color:var(--text-5); line-height: 1.5; }
.v { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); line-height: 1.5; word-break: break-all; text-align: right; }
.v.ph { color:var(--text-6); }
</style>
