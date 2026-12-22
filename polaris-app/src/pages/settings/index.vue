<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="设置" :show-back="true" />

    <view class="section">
      <text class="section-head">通用</text>
      <view class="card">
        <view class="row" @tap="openThemePicker">
          <view class="row-left">
            <view class="row-icon" style="background:#4b5563">
              <image class="row-icon-img" :src="iconUri('theme')" mode="aspectFit" />
            </view>
            <text class="row-label">主题模式</text>
          </view>
          <text class="row-value">{{ currentModeLabel }}</text>
          <text class="row-arrow">›</text>
        </view>
        <view class="row" @tap="openLayoutPicker">
          <view class="row-left">
            <view class="row-icon" style="background:#2f54eb">
              <image class="row-icon-img" :src="iconUri('layout')" mode="aspectFit" />
            </view>
            <text class="row-label">工作台布局</text>
          </view>
          <text class="row-value">{{ currentLayoutLabel }}</text>
          <text class="row-arrow">›</text>
        </view>
      </view>
    </view>

    <view class="section">
      <text class="section-head">消息通知</text>
      <view class="card">
        <view class="row" @tap="openNoticeSettings">
          <view class="row-left">
            <view class="row-icon" style="background:#2f54eb">
              <image class="row-icon-img" :src="iconUri('notice')" mode="aspectFit" />
            </view>
            <view class="row-text">
              <text class="row-label">消息通知设置</text>
              <text class="row-desc">分类提醒、夜间免打扰</text>
            </view>
          </view>
          <text class="row-arrow">›</text>
        </view>
      </view>
    </view>

    <view v-if="canApprovalConfig" class="section">
      <text class="section-head">审批配置</text>
      <view class="card">
        <view v-if="canDelegateView" class="row" @tap="openDelegateConfig">
          <view class="row-left">
            <view class="row-icon" style="background:#2f54eb">
              <image class="row-icon-img" :src="iconUri('delegate')" mode="aspectFit" />
            </view>
            <text class="row-label">{{ elementName('approval:delegate:view', '转签配置') }}</text>
          </view>
          <text class="row-arrow">›</text>
        </view>
        <view v-if="canOpinionView" class="row" @tap="openOpinionConfig">
          <view class="row-left">
            <view class="row-icon" style="background:#13a8a8">
              <image class="row-icon-img" :src="iconUri('opinion')" mode="aspectFit" />
            </view>
            <text class="row-label">{{ elementName('approval:opinion:view', '常用审批语') }}</text>
          </view>
          <text class="row-arrow">›</text>
        </view>
      </view>
    </view>

    <view class="section">
      <text class="section-head">考勤</text>
      <view class="card">
        <view class="row" @tap="onToggleAutoPunch">
          <view class="row-left">
            <view class="row-icon" style="background:#52c41a">
              <image class="row-icon-img" :src="iconUri('attendance')" mode="aspectFit" />
            </view>
            <view class="row-text">
              <text class="row-label">自动打卡</text>
              <text class="row-desc">打卡范围内自动完成上下班打卡</text>
            </view>
          </view>
          <view class="switch" :class="{ on: autoPunchEnabled }"><view class="switch-knob" /></view>
        </view>
      </view>
    </view>

    <view class="section">
      <text class="section-head">安全与存储</text>
      <view class="card">
        <view
          class="row"
          :class="{ disabled: biometricChecked && !biometricAvailable }"
          @tap="onToggleBiometric"
        >
          <view class="row-left">
            <view class="row-icon" style="background:#0958d9">
              <image class="row-icon-img" :src="iconUri('biometric')" mode="aspectFit" />
            </view>
            <view class="row-text">
              <text class="row-label">生物锁</text>
              <text class="row-desc">{{ biometricDesc }}</text>
            </view>
          </view>
          <view class="switch" :class="{ on: biometricEnabled }"><view class="switch-knob" /></view>
        </view>
        <view class="row" @tap="onClearCache">
          <view class="row-left">
            <view class="row-icon" style="background:#13a8a8">
              <image class="row-icon-img" :src="iconUri('cache')" mode="aspectFit" />
            </view>
            <text class="row-label">清除缓存</text>
          </view>
          <text class="row-value">接口数据缓存</text>
          <text class="row-arrow">›</text>
        </view>
      </view>
    </view>

    <view class="section">
      <text class="section-head">常用应用</text>
      <view class="card">
        <view class="row" @tap="openCommonApps">
          <view class="row-left">
            <view class="row-icon" style="background:#fa8c16">
              <image class="row-icon-img" :src="iconUri('star')" mode="aspectFit" />
            </view>
            <view class="row-text">
              <text class="row-label">常用应用</text>
              <text class="row-desc">设置工作台顶部常用功能</text>
            </view>
          </view>
          <text class="row-value">已选 {{ selectedCount }} 项</text>
          <text class="row-arrow">›</text>
        </view>
      </view>
    </view>

    <!-- 主题模式选择：底部动作面板 -->
    <view v-if="themePickerVisible" class="picker-mask" @tap="closeThemePicker">
      <view class="picker-sheet" @tap.stop>
        <view class="picker-head">
          <text class="picker-title">主题模式</text>
          <text class="picker-sub">选择应用的显示外观</text>
        </view>
        <view class="picker-options">
          <view
            v-for="opt in themeOptions"
            :key="opt.value"
            class="picker-option"
            :class="{ active: themeMode === opt.value }"
            @tap="onPickTheme(opt.value)"
          >
            <view class="picker-option-icon">{{ opt.mark }}</view>
            <view class="picker-option-text">
              <text class="picker-option-label">{{ opt.label }}</text>
              <text class="picker-option-desc">{{ opt.desc }}</text>
            </view>
            <text v-if="themeMode === opt.value" class="picker-option-check">✓</text>
          </view>
        </view>
        <view class="picker-cancel" @tap="closeThemePicker">取消</view>
      </view>
    </view>

    <!-- 工作台布局选择 -->
    <view v-if="layoutPickerVisible" class="picker-mask" @tap="closeLayoutPicker">
      <view class="picker-sheet" @tap.stop>
        <view class="picker-head">
          <text class="picker-title">工作台布局</text>
          <text class="picker-sub">选择你习惯的展示方式，只影响工作台</text>
        </view>
        <view class="picker-options">
          <view
            v-for="opt in layoutOptions"
            :key="opt.code"
            class="picker-option"
            :class="{ active: currentLayout === opt.code }"
            @tap="onPickLayout(opt.code)"
          >
            <view class="picker-option-icon layout-icon" :style="layoutMask(opt.code)"></view>
            <view class="picker-option-text">
              <text class="picker-option-label">
                {{ opt.name }}
                <text v-if="opt.badge" class="layout-badge">{{ opt.badge }}</text>
              </text>
              <text class="picker-option-desc">{{ opt.desc }}</text>
            </view>
            <text v-if="currentLayout === opt.code" class="picker-option-check">✓</text>
          </view>
        </view>
        <view class="picker-cancel" @tap="closeLayoutPicker">取消</view>
      </view>
    </view>

    <view v-if="cacheToastVisible" class="cache-toast">
      <text class="cache-toast-check">✓</text>
      <text class="cache-toast-text">{{ cacheToastText }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import {
  themeMode, themeClass, setTheme, applyPageChrome, type ThemeMode,
} from '@/services/theme'
import {
  layoutOptions, layoutName, readWorkbenchLayout, saveWorkbenchLayout,
  type WorkbenchLayout,
} from '@/services/workbench-layout'
import { readCommonApps } from '@/services/home-prefs'
import { readBiometricEnabled, saveBiometricEnabled } from '@/services/security-prefs'
import { readAutoPunchEnabled, saveAutoPunchEnabled } from '@/services/auto-punch'
import { checkBiometricStatus, type BiometricStatus } from '@/core/security/biometrics'
import { invalidateCache } from '@/core/network/api-client'
import { iconUri } from '@/services/icons'
import { elementName, isElementVisible } from '@/core/authz/element-access'
import AppNavbar from '@/components/AppNavbar.vue'

const canDelegateView = computed(() => isElementVisible('approval:delegate:view'))
const canOpinionView = computed(() => isElementVisible('approval:opinion:view'))
const canApprovalConfig = computed(() => canDelegateView.value || canOpinionView.value)
function openDelegateConfig() { uni.navigateTo({ url: '/pages/delegate-config/index' }) }
function openOpinionConfig() { uni.navigateTo({ url: '/pages/opinion-config/index' }) }
function openNoticeSettings() { uni.navigateTo({ url: '/pages/notice-settings/index' }) }

type ThemeOption = { value: ThemeMode; label: string; mark: string; desc: string }
const themeOptions: ThemeOption[] = [
  { value: 'light', label: '浅色模式', mark: '☀', desc: '始终使用浅色外观' },
  { value: 'dark', label: '深色模式', mark: '☾', desc: '始终使用深色外观' },
  { value: 'system', label: '跟随系统', mark: '⚙', desc: '随系统设置自动切换' },
]

const layoutMask = (code: string) => ({
  '-webkit-mask-image': `url("${iconUri(code)}")`,
  'mask-image': `url("${iconUri(code)}")`,
})

const selectedCount = ref(readCommonApps().length)
const currentModeLabel = computed(() =>
  themeOptions.find((o) => o.value === themeMode.value)?.label || '浅色模式')

/** 自动打卡开关：仅持久化，实际检测在 App 启动/回前台时由 auto-punch 服务静默执行 */
const autoPunchEnabled = ref(readAutoPunchEnabled())
function onToggleAutoPunch() {
  const next = !autoPunchEnabled.value
  saveAutoPunchEnabled(next)
  autoPunchEnabled.value = next
  showToast(next ? '自动打卡已开启' : '自动打卡已关闭')
}

function openCommonApps() {
  uni.navigateTo({ url: '/pages/common-apps/index' })
}

const themePickerVisible = ref(false)
function openThemePicker() { themePickerVisible.value = true }
function closeThemePicker() { themePickerVisible.value = false }
function onPickTheme(value: ThemeMode) { setTheme(value); closeThemePicker() }

/** 生物锁开关：始终显示；仅在设备支持并已录入指纹/面容时可切换，否则提示并不改动开关 */
const biometricAvailable = ref(false)
const biometricChecked = ref(false)
const biometricStatus = ref<BiometricStatus>('unsupported')
const biometricEnabled = ref(readBiometricEnabled())
const biometricDesc = computed(() => {
  if (!biometricChecked.value || biometricStatus.value === 'available') return '从后台返回时拦截至开屏页验证指纹或面容'
  return biometricStatus.value === 'not-enrolled' ? '请先在系统设置中录入指纹或面容' : '当前设备不支持生物识别'
})
function onToggleBiometric() {
  if (biometricChecked.value && !biometricAvailable.value) {
    showToast(biometricStatus.value === 'not-enrolled' ? '请先在系统设置中录入指纹或面容' : '当前设备不支持生物识别')
    return
  }
  const next = !biometricEnabled.value
  saveBiometricEnabled(next)
  biometricEnabled.value = next
  showToast(next ? '生物锁已开启' : '生物锁已关闭')
}

/** 清除缓存提示（自绘 toast，避免部分真机 showToast 不自动消失） */
const cacheToastVisible = ref(false)
const cacheToastText = ref('')
let cacheToastTimer: ReturnType<typeof setTimeout> | null = null
function showToast(text: string) {
  cacheToastText.value = text
  cacheToastVisible.value = true
  if (cacheToastTimer) clearTimeout(cacheToastTimer)
  cacheToastTimer = setTimeout(() => {
    cacheToastVisible.value = false
    cacheToastTimer = null
  }, 1500)
}
function onClearCache() {
  invalidateCache()
  showToast('缓存已清除')
}

const layoutPickerVisible = ref(false)
const currentLayout = ref<WorkbenchLayout>(readWorkbenchLayout())
const currentLayoutLabel = computed(() => layoutName(currentLayout.value))
function openLayoutPicker() {
  currentLayout.value = readWorkbenchLayout()
  layoutPickerVisible.value = true
}
function closeLayoutPicker() { layoutPickerVisible.value = false }
function onPickLayout(value: WorkbenchLayout) {
  saveWorkbenchLayout(value)
  currentLayout.value = value
  closeLayoutPicker()
}

onShow(() => {
  applyPageChrome()
  selectedCount.value = readCommonApps().length
  currentLayout.value = readWorkbenchLayout()
  biometricEnabled.value = readBiometricEnabled()
  autoPunchEnabled.value = readAutoPunchEnabled()
  void checkBiometricStatus().then((status) => {
    biometricStatus.value = status
    biometricAvailable.value = status === 'available'
    biometricChecked.value = true
  })
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background: var(--bg-page); padding-bottom: 48rpx; }
.card { margin: 24rpx 28rpx; background: var(--bg-card); border-radius: 20rpx; overflow: hidden; box-shadow: var(--card-shadow); }
.row { display: flex; align-items: center; justify-content: space-between; padding: 22rpx 28rpx; border-bottom: 2rpx solid var(--line); }
.row:last-child { border-bottom: none; }
.row.disabled { opacity: 0.45; }
.row.disabled .switch { background: var(--line); }
.row-left { display: flex; align-items: center; }
.row-icon { width: 56rpx; height: 56rpx; border-radius: 22rpx; background: var(--bg-soft); display: flex; align-items: center; justify-content: center; }
.row-icon-img { width: 32rpx; height: 32rpx; }
.row-label { font-size: 28rpx; color: var(--text-2); margin-left: 20rpx; }
.row-text { display: flex; flex-direction: column; margin-left: 20rpx; }
.row-text .row-label { margin-left: 0; }
.row-desc { font-size: 22rpx; color: var(--text-5); margin-top: 4rpx; }
.switch { width: 84rpx; height: 48rpx; border-radius: 999rpx; background: var(--line); position: relative; transition: background 160ms ease-out; }
.switch.on { background: var(--primary); }
.switch-knob { position: absolute; top: 4rpx; left: 4rpx; width: 40rpx; height: 40rpx; border-radius: 50%; background: var(--bg-card); box-shadow: 0 2rpx 6rpx rgba(0,0,0,0.15); transition: left 160ms ease-out; }
.switch.on .switch-knob { left: 40rpx; }
.row-value { font-size: 26rpx; color: var(--text-5); margin-left: auto; margin-right: 12rpx; }
.row-arrow { font-size: 34rpx; color: var(--text-6); }

.section-head { display: block; font-size: 26rpx; color: var(--text-3); margin: 36rpx 32rpx 12rpx; }

.picker-mask { position: fixed; left: 0; right: 0; top: 0; bottom: 0; z-index: 300; background: rgba(0, 0, 0, 0.45); display: flex; align-items: flex-end; }
.picker-sheet { width: 100%; box-sizing: border-box; padding: 12rpx 24rpx calc(24rpx + env(safe-area-inset-bottom)); background: var(--bg-card); border-radius: 28rpx 28rpx 0 0; }
.picker-head { padding: 20rpx 12rpx 24rpx; text-align: center; }
.picker-title { display: block; font-size: 34rpx; font-weight: 600; color: var(--text-1); }
.picker-sub { display: block; font-size: 22rpx; color: var(--text-5); margin-top: 8rpx; }
.picker-options { background: var(--bg-soft); border-radius: 20rpx; overflow: hidden; }
.picker-option { display: flex; align-items: center; padding: 24rpx; border-bottom: 2rpx solid var(--line); }
.picker-option:last-child { border-bottom: none; }
.picker-option.active { background: var(--tint-brand); }
.picker-option-icon { width: 56rpx; height: 56rpx; border-radius: 50%; flex-shrink: 0; display: flex; align-items: center; justify-content: center; font-size: 34rpx; color: var(--on-accent); background: var(--text-4); }
.picker-option:nth-child(1) .picker-option-icon { background: var(--fg-warn); }
.picker-option:nth-child(2) .picker-option-icon { background: var(--primary); }
.picker-option:nth-child(3) .picker-option-icon { background: var(--fg-success); }
.picker-option-icon.layout-icon { background: var(--primary); }
.picker-option-text { display: flex; flex-direction: column; margin-left: 20rpx; flex: 1; }
.picker-option-label { font-size: 28rpx; color: var(--text-2); }
.picker-option-desc { font-size: 22rpx; color: var(--text-5); margin-top: 6rpx; }
.picker-option-check { font-size: 34rpx; color: var(--primary); font-weight: 700; }
.layout-badge { display: inline-block; margin-left: 12rpx; padding: 2rpx 12rpx; border-radius: 999rpx; background: var(--tint-brand); font-size: 20rpx; color: var(--primary); vertical-align: middle; }
.picker-cancel { margin-top: 20rpx; padding: 26rpx 0; text-align: center; background: var(--bg-card); border-radius: 20rpx; font-size: 28rpx; color: var(--text-3); }

.cache-toast {
  position: fixed; left: 50%; top: 44%; z-index: 400;
  transform: translate(-50%, -50%);
  min-width: 220rpx; box-sizing: border-box;
  display: flex; flex-direction: column; align-items: center;
  padding: 32rpx 36rpx; border-radius: 20rpx;
  background: rgba(17, 24, 39, 0.88);
}
.cache-toast-check { color: var(--on-accent); font-size: 44rpx; line-height: 56rpx; font-weight: 600; }
/* toast 文案强制单行，避免「当前设备不支持生物识别」等长文案在 flex 列容器里被压成两行 */
.cache-toast-text { color: var(--on-accent); font-size: 28rpx; margin-top: 16rpx; white-space: nowrap; }
</style>
