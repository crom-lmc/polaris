<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="个人资料" />
    <view class="fpe-body">
      <view v-if="loading" class="fpe-state">加载中…</view>
      <template v-else>
        <!-- 头像：口径与 PC ProfileEditView 一致，存账号中心、全端通用 -->
        <view class="fpe-card">
          <view class="fpe-card-head">
            <text class="fpe-card-title">头像</text>
            <text class="fpe-card-sub">全端通用 · 最大 5MB</text>
          </view>
          <view class="fpe-avatar-preview">
            <AppAvatar :avatar-url="avatarUrl" :seed="accountId || form.nickname || 'me'" :size="128" />
          </view>
          <view class="fpe-builtin-grid">
            <view
              v-for="n in 8"
              :key="n"
              class="fpe-builtin-item"
              :class="{ active: avatarValue === `builtin:${n}` }"
              @tap="chooseBuiltin(n)"
            >
              <AppAvatar :avatar-url="`builtin:${n}`" :seed="`avatar-${n}`" :size="72" />
            </view>
          </view>
          <view class="fpe-avatar-actions">
            <text class="fpe-btn ghost" @tap="pickAndUpload">{{ uploading ? '上传中…' : '自行上传头像' }}</text>
            <text v-if="avatarValue" class="fpe-btn ghost danger" @tap="clearAvatar">移除头像</text>
          </view>
          <text v-if="avatarMsg" class="fpe-msg">{{ avatarMsg }}</text>
        </view>

        <!-- 基本信息 -->
        <view class="fpe-card">
          <view class="fpe-card-head">
            <text class="fpe-card-title">基本信息</text>
            <text class="fpe-card-sub">公开显示</text>
          </view>
          <view class="fpe-field-label">论坛显示名 <text class="fpe-counter">{{ form.nickname.length }}/50</text></view>
          <input v-model="form.nickname" class="fpe-input" maxlength="50" placeholder="留空时使用 SSO 用户名" />
          <view class="fpe-field-label">个人简介 <text class="fpe-counter">{{ form.bio.length }}/500</text></view>
          <textarea v-model="form.bio" class="fpe-textarea" maxlength="500" placeholder="介绍你的兴趣、经验或正在关注的内容" />
          <view class="fpe-field-label">所在地</view>
          <input v-model="form.location" class="fpe-input" maxlength="100" placeholder="例如：上海" />
          <view class="fpe-field-label">个人主页</view>
          <input v-model="form.website" class="fpe-input" maxlength="255" placeholder="https://example.com" />
        </view>

        <text class="fpe-btn primary block" :class="{ disabled: saving }" @tap="save">
          {{ saving ? '保存中…' : '保存资料' }}
        </text>
        <text v-if="error" class="fpe-msg error">{{ error }}</text>
        <text v-if="message" class="fpe-msg success">{{ message }}</text>
      </template>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import {
  fetchCurrentAccount, updateAccountAvatar, uploadAccountAvatar,
} from '@/services/business-api'
import { pickImages } from '@/services/file-picker'
import {
  fetchForumProfile, updateForumProfile,
} from '@/services/forum-api'

const loading = ref(true)
const saving = ref(false)
const uploading = ref(false)
const error = ref('')
const message = ref('')
const avatarMsg = ref('')
const accountId = ref('')
/** 账号中心头像原值：builtin:N 或公开直链，空为默认 */
const avatarValue = ref('')
const form = ref({ nickname: '', bio: '', location: '', website: '' })

const avatarUrl = computed(() => avatarValue.value)

function resetMsg() {
  error.value = ''
  message.value = ''
  avatarMsg.value = ''
}

async function load() {
  loading.value = true
  try {
    const [profile, account] = await Promise.all([fetchForumProfile(), fetchCurrentAccount()])
    form.value = {
      nickname: profile.nickname || '',
      bio: profile.bio || '',
      location: profile.location || '',
      website: profile.website || '',
    }
    accountId.value = account.id || ''
    avatarValue.value = account.avatarUrl || ''
  } catch (e) {
    error.value = (e as Error)?.message || '资料加载失败'
  } finally {
    loading.value = false
  }
}

/** 头像存账号中心后即时生效；头像 claim 随令牌下发，返回列表页 onShow 会重拉账号信息。 */
async function setAvatar(value: string, okMsg: string) {
  resetMsg()
  try {
    await updateAccountAvatar(value)
    avatarValue.value = value
    avatarMsg.value = okMsg
  } catch (e) {
    avatarMsg.value = (e as Error)?.message || '头像设置失败'
  }
}

function chooseBuiltin(n: number) {
  const value = `builtin:${n}`
  if (value === avatarValue.value) return
  void setAvatar(value, '头像已更新，全端同步生效')
}

/** 自行上传：相册/拍照选一张 → base64 → 账号中心上传 → 设为头像（PC 同款流程，5MB 上限）。 */
async function pickAndUpload() {
  if (uploading.value) return
  resetMsg()
  const files = await pickImages(1)
  if (!files.length) return
  const file = files[0]
  if (file.base64.length * 3 / 4 > 5 * 1024 * 1024) {
    avatarMsg.value = '头像不能超过 5MB'
    return
  }
  uploading.value = true
  try {
    const url = await uploadAccountAvatar({ name: file.name || 'avatar.png', type: file.type || 'image/png', base64: file.base64 })
    await updateAccountAvatar(url)
    avatarValue.value = url
    avatarMsg.value = '头像已更新，全端同步生效'
  } catch (e) {
    avatarMsg.value = (e as Error)?.message || '头像上传失败'
  } finally {
    uploading.value = false
  }
}

function clearAvatar() {
  void setAvatar('', '已恢复默认头像')
}

async function save() {
  if (saving.value) return
  saving.value = true
  resetMsg()
  try {
    await updateForumProfile({
      nickname: form.value.nickname.trim(),
      bio: form.value.bio.trim(),
      location: form.value.location.trim(),
      website: form.value.website.trim(),
    })
    message.value = '个人资料已保存'
    uni.showToast({ title: '已保存', icon: 'success' })
  } catch (e) {
    error.value = (e as Error)?.message || '资料保存失败'
    uni.showToast({ title: error.value, icon: 'none' })
  } finally {
    saving.value = false
  }
}

onLoad(() => { void load() })
onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height: 100vh; background: var(--bg-page); }
.fpe-body { padding: 16rpx 24rpx 60rpx; }
.fpe-state { text-align: center; padding: 80rpx 0; color: var(--text-3); font-size: 26rpx; }
.fpe-card { background: var(--bg-card); border: 1rpx solid var(--line); border-radius: 20rpx; padding: 28rpx; margin-bottom: 20rpx; box-shadow: var(--card-shadow); }
.fpe-card-head { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 20rpx; }
.fpe-card-title { font-size: 28rpx; font-weight: 700; color: var(--text-1); }
.fpe-card-sub { font-size: 22rpx; color: var(--text-5); }
.fpe-avatar-preview { display: flex; justify-content: center; margin: 8rpx 0 24rpx; }
.fpe-builtin-grid { display: flex; flex-wrap: wrap; gap: 16rpx; justify-content: center; }
.fpe-builtin-item { padding: 6rpx; border-radius: 50%; border: 3rpx solid transparent; }
.fpe-builtin-item.active { border-color: var(--primary); }
.fpe-avatar-actions { display: flex; gap: 16rpx; margin-top: 24rpx; }
.fpe-avatar-actions .fpe-btn { flex: 1; }
.fpe-field-label { font-size: 24rpx; color: var(--text-3); margin: 20rpx 0 10rpx; }
.fpe-counter { font-size: 20rpx; color: var(--text-5); float: right; }
.fpe-input { width: 100%; box-sizing: border-box; height: var(--input-h); padding: 0 24rpx; background: var(--bg-soft); border: 1rpx solid var(--line); border-radius: var(--radius-btn); font-size: 26rpx; color: var(--text-1); }
.fpe-textarea { width: 100%; box-sizing: border-box; height: 180rpx; padding: 20rpx 24rpx; background: var(--bg-soft); border: 1rpx solid var(--line); border-radius: var(--radius-btn); font-size: 26rpx; color: var(--text-1); }
.fpe-btn { display: inline-block; text-align: center; font-size: 26rpx; line-height: 76rpx; height: 76rpx; padding: 0 28rpx; border-radius: 20rpx; font-weight: 600; box-sizing: border-box; }
.fpe-btn.ghost { background: var(--bg-soft); color: var(--text-2); border: 1rpx solid var(--line); }
.fpe-btn.ghost.danger { color: var(--danger); }
.fpe-btn.primary { background: var(--primary); color: var(--on-accent); border: 1rpx solid var(--primary); }
.fpe-btn.block { display: block; width: 100%; }
.fpe-btn.disabled { opacity: .6; }
.fpe-msg { display: block; font-size: 22rpx; color: var(--text-4); text-align: center; margin-top: 16rpx; }
.fpe-msg.error { color: var(--danger); }
.fpe-msg.success { color: var(--success); }
</style>
