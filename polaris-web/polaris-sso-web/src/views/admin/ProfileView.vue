<template>
  <div class="pf">
    <a-card title="头像" :bordered="false" class="card">
      <div class="avatar-setting">
        <div class="avatar-current">
          <UserAvatar :name="displayName" :avatar-url="currentAvatar" :size="88" />
          <div class="avatar-current-tip">当前头像</div>
        </div>
        <div class="avatar-options">
          <div class="opt-title">选择内置卡通头像</div>
          <div class="builtin-grid">
            <button
              v-for="n in 8"
              :key="n"
              type="button"
              class="builtin-item"
              :class="{ active: currentAvatar === `builtin:${n}` }"
              :title="`卡通头像 ${n}`"
              @click="chooseBuiltin(n)"
            >
              <UserAvatar :name="`avatar-${n}`" :avatar-url="`builtin:${n}`" :size="44" />
            </button>
          </div>
          <div class="opt-title upload-title">或自行上传</div>
          <a-upload
            :show-upload-list="false"
            :before-upload="beforeUpload"
            accept="image/jpeg,image/png,image/gif,image/webp"
          >
            <a-button :loading="uploading"><upload-outlined />{{ uploading ? '上传中…' : '上传新头像' }}</a-button>
          </a-upload>
          <a-button v-if="currentAvatar" type="link" danger size="small" class="clear-btn" @click="clearAvatar">移除头像</a-button>
        </div>
      </div>
    </a-card>

    <a-card title="个人信息" :bordered="false" class="card profile-card">
      <div class="profile-desc">
        <div class="profile-row">
          <div class="profile-label">登录名</div>
          <div class="profile-value">{{ user?.username || '-' }}</div>
        </div>
        <div class="profile-row">
          <div class="profile-label">昵称</div>
          <div class="profile-value">{{ user?.nickname || '-' }}</div>
        </div>
        <div class="profile-row">
          <div class="profile-label">身份</div>
          <div class="profile-value">{{ user?.superAdmin ? '超级管理员' : '普通用户' }}</div>
        </div>
        <div class="profile-row">
          <div class="profile-label">权限码</div>
          <div class="profile-value">{{ user?.permissions?.length || 0 }} 项</div>
        </div>
        <div class="profile-row">
          <div class="profile-label">可访问应用</div>
          <div class="profile-value">
            <a-tag v-for="app in appList" :key="app.code" color="blue" style="margin: 2px">{{ app.name }}</a-tag>
            <span v-if="!appList.length">-</span>
          </div>
        </div>
      </div>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { message } from 'ant-design-vue'
import { UploadOutlined } from '@ant-design/icons-vue'
import type { UploadProps } from 'ant-design-vue'
import UserAvatar from '@shared/UserAvatar.vue'
import { useUserStore } from '@/stores/user'
import { updateMyAvatar, uploadMyAvatar } from '@/api/accounts'
import { refreshTokens } from '@/api/auth'
import { getRefreshToken, setTokens } from '@/utils/token'

const store = useUserStore()
const { user, appList } = storeToRefs(store)
const uploading = ref(false)

const displayName = computed(() => user.value?.nickname || user.value?.username || '用户')
const currentAvatar = computed(() => user.value?.avatarUrl || '')

/** 头像存库后刷新 JWT（avatar claim 随 token 下发）与身份快照，保证顶栏/各端立即一致 */
async function afterAvatarSaved() {
  try {
    const refresh = getRefreshToken()
    if (refresh) {
      const res = await refreshTokens(refresh)
      setTokens(res.data.accessToken, res.data.refreshToken)
    }
  } catch {
    // 刷新失败不阻断：身份快照仍会更新，token 自然过期后重签也会带上新头像
  }
  await store.refreshMe()
}

/** 选内置卡通：立即保存并刷新身份快照，全端生效 */
async function chooseBuiltin(n: number) {
  const value = `builtin:${n}`
  if (value === currentAvatar.value) return
  try {
    await updateMyAvatar(value)
    await afterAvatarSaved()
    message.success('头像已更新')
  } catch {
    message.error('保存失败，请重试')
  }
}

async function clearAvatar() {
  try {
    await updateMyAvatar('')
    await afterAvatarSaved()
    message.success('已恢复默认头像')
  } catch {
    message.error('保存失败，请重试')
  }
}

const beforeUpload: UploadProps['beforeUpload'] = async (file) => {
  const isImage = (file.type || '').startsWith('image/')
  if (!isImage) {
    message.error('仅支持图片格式')
    return false
  }
  if ((file.size || 0) > 5 * 1024 * 1024) {
    message.error('头像不能超过 5MB')
    return false
  }
  uploading.value = true
  try {
    const base64 = await readAsBase64(file)
    const res = await uploadMyAvatar({
      content: base64,
      originalName: (file as File).name || 'avatar.png',
      contentType: file.type || 'image/png'
    })
    await updateMyAvatar(res.data)
    await afterAvatarSaved()
    message.success('头像已更新')
  } catch {
    message.error('上传失败，请重试')
  } finally {
    uploading.value = false
  }
  return false
}

function readAsBase64(file: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || '').split(',')[1] || '')
    reader.onerror = reject
    reader.readAsDataURL(file)
  })
}
</script>

<style scoped>
.pf { padding-top: 24px; display: flex; flex-direction: column; gap: 16px; }
.card { max-width: 720px; }
.avatar-setting { display: flex; gap: 32px; align-items: flex-start; }
.avatar-current { display: flex; flex-direction: column; align-items: center; gap: 10px; padding-right: 28px; border-right: 1px solid var(--border-color, #eee); }
.avatar-current-tip { font-size: 12px; color: var(--muted, #999); }
.avatar-options { flex: 1; min-width: 0; }
.opt-title { font-size: 14px; color: var(--text-color, #333); margin-bottom: 12px; }
.upload-title { margin-top: 20px; }
/* 8 个头像等宽铺满：列用 minmax(0,1fr) 允许收缩，避免固定 1fr 被内容撑破导致最后一个溢出卡片 */
.builtin-grid { display: grid; grid-template-columns: repeat(8, minmax(0, 1fr)); gap: 6px; }
.builtin-item { min-width: 0; padding: 2px; border: 2px solid transparent; border-radius: 50%; background: transparent; cursor: pointer; line-height: 0; transition: border-color .15s; }
.builtin-item :deep(.shared-avatar) { width: 100%; height: auto; aspect-ratio: 1 / 1; }
.builtin-item:hover { border-color: var(--border-color, #ddd); }
.builtin-item.active { border-color: var(--primary-color, #5b67f1); }
.clear-btn { margin-left: 12px; }
/* 个人信息：自定义行布局，label 固定宽度强制横排，彻底摆脱 descriptions table 列宽被撑窄的问题 */
.profile-desc { border: 1px solid var(--border-color, #f0f0f0); border-radius: 6px; overflow: hidden; }
.profile-row { display: flex; align-items: flex-start; min-height: 46px; }
.profile-row + .profile-row { border-top: 1px solid var(--border-color, #f0f0f0); }
.profile-label { flex: 0 0 96px; width: 96px; box-sizing: border-box; padding: 12px 12px; background: #fafafa; color: rgba(0, 0, 0, .85); font-weight: 600; white-space: nowrap; word-break: keep-all; line-height: 22px; }
.profile-value { flex: 1; min-width: 0; box-sizing: border-box; padding: 12px 12px; line-height: 22px; word-break: break-word; }
</style>
