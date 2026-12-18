<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="工作台" :show-back="false" />

    <!-- 原版：一级分组大卡片 + 四列宫格 -->
    <view v-if="layoutMode === 'classic'" class="groups">
      <view v-for="group in visibleGroups" :key="group.name" class="group">
        <view class="group-head">
          <view class="group-bar"></view>
          <text class="group-title">{{ group.name }}</text>
          <text class="group-count">{{ group.apps.length }} 个功能</text>
        </view>
        <view class="grid">
          <view v-for="app in group.apps" :key="app.code" class="app-item" @tap="onOpen(app)">
            <view class="app-icon" :style="{ background: app.color }">
              <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 紧凑宫格：打卡置顶 + 搜索 + 分类筛选 + 统一宫格（新设计） -->
    <view v-else class="wrap compact">
      <view class="punch-card" @tap="onOpenPunch">
        <view class="punch-info">
          <text class="punch-kicker">今日打卡</text>
          <view class="punch-times">
            <view class="punch-seg">
              <text class="punch-seg-label">上班</text>
              <text class="punch-seg-val" :class="{ missing: !clockIn }">{{ clockIn || '未打卡' }}</text>
            </view>
            <text class="punch-sep">·</text>
            <view class="punch-seg">
              <text class="punch-seg-label">下班</text>
              <text class="punch-seg-val" :class="{ missing: !clockOut }">{{ clockOut || '未打卡' }}</text>
            </view>
          </view>
        </view>
        <view class="punch-btn">打卡</view>
      </view>

      <view class="search-card">
        <view class="search-glass"><view class="search-glass-handle"></view></view>
        <input v-model="keyword" class="search-input" placeholder="搜索功能" confirm-type="search" />
        <view v-if="keyword" class="search-clear" @tap="keyword = ''">×</view>
      </view>

      <scroll-view scroll-x class="chips">
        <text
          v-for="cat in categories"
          :key="cat.code"
          class="chip"
          :class="{ active: category === cat.code }"
          @tap="category = cat.code"
        >{{ cat.name }}</text>
      </scroll-view>

      <view v-if="showCommon" class="compact-section">
        <view class="section-head">
          <view class="section-bar"></view>
          <text class="section-title">常用</text>
          <text class="section-count">{{ commonApps.length }} 项</text>
        </view>
        <view class="tile-grid">
          <view v-for="app in commonApps" :key="app.code" class="tile" @tap="onOpen(app)">
            <view class="tile-icon" :style="{ background: app.color }">
              <image class="tile-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="tile-name">{{ app.name }}</text>
          </view>
        </view>
      </view>

      <view v-for="group in filteredGroups" :key="group.name" class="compact-section">
        <view class="section-head">
          <view class="section-bar"></view>
          <text class="section-title">{{ groupShort(group.name) }}</text>
          <text class="section-count">{{ group.apps.length }} 项</text>
        </view>
        <view class="tile-grid">
          <view v-for="app in group.apps" :key="app.code" class="tile" @tap="onOpen(app)">
            <view class="tile-icon" :style="{ background: app.color }">
              <image class="tile-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="tile-name">{{ app.name }}</text>
          </view>
        </view>
      </view>

      <view v-if="!filteredGroups.length && !showCommon" class="empty">没有匹配的功能</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handleTabBarBackPress } from '@/core/back-exit'
import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import { iconUri } from '@/services/icons'
import {
  readWorkbenchLayout,
  type WorkbenchLayout,
} from '@/services/workbench-layout'
import { filterVisibleGroups, initAppAccess } from '@/core/authz/app-access'
import { findFeature, groupFeatures, type FeatureDef } from '@/services/features'
import { fetchAttendanceSnapshot } from '@/services/business-api'
import { readCommonApps } from '@/services/home-prefs'

type Snapshot = Awaited<ReturnType<typeof fetchAttendanceSnapshot>>

const GROUP_SHORT: Record<string, string> = {
  '北极星宿·人事中心': '人事',
  '北极星账·财务中心': '财务',
  '北极星会·会议管理': '会议',
  '北极星仓·资产中心': '资产',
  '北极星驿·服务台': '服务',
  '北极星卷·知识库': '知识',
  '北极星空·员工社区': '社区',
  '常用工具': '工具',
}
/** 一级/二级菜单统一由功能注册表派生，新增功能只改 services/features.ts。 */
const groups = groupFeatures()
const visibleGroups = ref(groups)
const commonCodes = ref<string[]>(readCommonApps())
const layoutMode = ref<WorkbenchLayout>(readWorkbenchLayout())
const category = ref('ALL')
const keyword = ref('')
const snapshot = ref<Snapshot | null>(null)

const groupShort = (name: string) => GROUP_SHORT[name] || name.replace(/^.*·/, '')

const commonApps = computed(() =>
  commonCodes.value.map((code) => findFeature(code)).filter((a): a is FeatureDef => !!a),
)
const categories = computed(() => [
  { code: 'ALL', name: '全部' },
  ...visibleGroups.value.map((g) => ({ code: g.name, name: groupShort(g.name) })),
])
const kw = computed(() => keyword.value.trim().toLowerCase())
const showCommon = computed(() => {
  if (category.value !== 'ALL' || kw.value) return false
  return commonApps.value.length > 0
})
const filteredGroups = computed(() =>
  visibleGroups.value
    .filter((g) => category.value === 'ALL' || g.name === category.value)
    .map((g) => ({
      ...g,
      apps: kw.value
        ? g.apps.filter((a) => a.name.toLowerCase().includes(kw.value) || a.code.includes(kw.value))
        : g.apps,
    }))
    .filter((g) => g.apps.length > 0),
)
/** 后端未打卡时返回 "--"，统一规整为空，避免出现 "--:--" 却提示已打卡。 */
const cleanTime = (v?: string) => {
  const t = String(v || '').trim()
  return t && t !== '--' && t !== '--:--' ? t : ''
}
const clockIn = computed(() => cleanTime(snapshot.value?.clockIn))
const clockOut = computed(() => cleanTime(snapshot.value?.clockOut))

function onOpen(app: FeatureDef) {
  if (app.code === 'forum') {
    uni.navigateTo({ url: '/pages/forum/index' })
    return
  }
  uni.navigateTo({
    url: `/pages/feature/index?code=${app.code}&title=${encodeURIComponent(app.name)}`,
  })
}

function onOpenPunch() {
  const punch = findFeature('punch')
  if (punch) onOpen(punch)
}

async function loadSnapshot() {
  try {
    snapshot.value = await fetchAttendanceSnapshot()
  } catch {
    snapshot.value = null
  }
}

// tabBar 栈底页：物理返回键首次提示、再按退出，避免直接退到桌面
onBackPress((options) => handleTabBarBackPress(options.from))

onShow(() => {
  applyPageChrome()
  initAppAccess()
  // 布局偏好在「我的」页修改，返回工作台时重新读取
  layoutMode.value = readWorkbenchLayout()
  commonCodes.value = readCommonApps()
  visibleGroups.value = filterVisibleGroups(groups)
  void loadSnapshot()
})
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.wrap, .groups { padding: 28rpx 28rpx 0; }

.group {
  background:var(--bg-card); border-radius:20rpx; padding: 28rpx 28rpx 16rpx;
  margin-bottom: 24rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.group:last-child { margin-bottom: 0; }
.group-head { display: flex; align-items: center; margin-bottom: 28rpx; }
.group-bar { width: 8rpx; height: 32rpx; border-radius:8rpx; background:var(--primary); margin-right: 16rpx; }
.group-title { font-size: 30rpx; font-weight: 600; color:var(--text-1); }
.group-count { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.grid { display: flex; flex-wrap: wrap; }
.app-item { width: 25%; display: flex; flex-direction: column; align-items: center; margin-bottom: 28rpx; }
.app-icon { width: 96rpx; height: 96rpx; border-radius:26rpx; display: flex; align-items: center; justify-content: center; }
.icon-img { width: 52rpx; height: 52rpx; }
.app-name { font-size: 24rpx; color:var(--text-2); margin-top: 14rpx; text-align: center; }
.empty { width: 100%; text-align: center; padding: 48rpx 0; color: var(--text-5); font-size: 24rpx; }

/* 紧凑宫格：细边框、统一线性图标、精确间距，不用重阴影与彩色底块 */
.punch-card {
  display: flex; align-items: center; justify-content: space-between;
  padding: 32rpx 36rpx; border-radius: 28rpx;
  background: var(--tint-brand); border: 2rpx solid var(--line-brand);
}
.punch-info { display: flex; flex-direction: column; }
.punch-kicker { font-size: 24rpx; color: var(--text-4); }
.punch-times { display: flex; align-items: baseline; margin-top: 10rpx; }
.punch-seg { display: flex; align-items: baseline; }
.punch-seg-label { font-size: 22rpx; color: var(--text-4); margin-right: 10rpx; }
.punch-seg-val {
  font-size: 40rpx; font-weight: 600; line-height: 1.1; letter-spacing: -1rpx;
  font-variant-numeric: tabular-nums; color: var(--primary);
}
.punch-seg-val.missing { font-size: 30rpx; font-weight: 500; color: var(--text-4); }
.punch-sep { font-size: 30rpx; color: var(--text-5); margin: 0 20rpx; }
.punch-btn {
  width: 104rpx; height: 104rpx; border-radius: 50%; flex-shrink: 0;
  background: var(--primary); color: #ffffff; font-size: 28rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}

.search-card {
  display: flex; align-items: center; gap: 16rpx;
  background: var(--bg-card); border: 2rpx solid var(--line); border-radius: 20rpx;
  padding: 18rpx 24rpx; margin-top: 24rpx;
}
.search-glass {
  width: 22rpx; height: 22rpx; flex-shrink: 0; position: relative;
  border: 3rpx solid var(--text-3); border-radius: 50%;
}
.search-glass-handle {
  position: absolute; right: -9rpx; bottom: -4rpx;
  width: 11rpx; height: 3rpx; border-radius: 2rpx;
  background: var(--text-3); transform: rotate(45deg);
}
.search-input { flex: 1; font-size: 26rpx; color: var(--text-1); height: 44rpx; }
.search-clear { font-size: 36rpx; color: var(--text-4); line-height: 1; }

.chips { white-space: nowrap; margin-top: 24rpx; }
.chip {
  display: inline-flex; padding: 12rpx 28rpx; margin-right: 16rpx;
  border: 2rpx solid var(--line); border-radius: 999rpx;
  font-size: 24rpx; color: var(--text-3); background: var(--bg-card);
}
.chip.active { background: var(--primary); color: #ffffff; border-color: var(--primary); }

.compact-section {
  background: var(--bg-card); border-radius: 20rpx; padding: 28rpx 28rpx 16rpx;
  margin-top: 24rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.section-head { display: flex; align-items: center; margin-bottom: 20rpx; }
.section-bar { width: 8rpx; height: 30rpx; border-radius: 8rpx; background: var(--primary); margin-right: 14rpx; }
.section-title { font-size: 28rpx; font-weight: 600; color: var(--text-1); }
.section-count { margin-left: auto; font-size: 22rpx; color: var(--text-5); }
.tile-grid { display: flex; flex-wrap: wrap; }
.tile {
  width: calc(25% - 12rpx); display: flex; flex-direction: column; align-items: center;
  padding: 12rpx 8rpx; margin: 0 6rpx 8rpx; box-sizing: border-box;
}
.tile-icon { width: 96rpx; height: 96rpx; border-radius: 26rpx; display: flex; align-items: center; justify-content: center; }
.tile-img { width: 52rpx; height: 52rpx; }
.tile-name { font-size: 24rpx; color: var(--text-2); margin-top: 14rpx; text-align: center; }
</style>
