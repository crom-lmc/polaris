<template>
  <view v-if="visible" class="lt-mask" @tap="close">
    <view class="lt-dialog" @tap.stop>
      <view class="lt-head">
        <text class="lt-title">积分抽奖</text>
        <text class="lt-close" @tap.stop="close">×</text>
      </view>
      <text class="lt-sub">每次消耗 {{ cost }} 积分 · 今日剩余 {{ remaining }} 次</text>

      <!-- 方形九宫格：中心为抽奖按钮，奖项按顺时针环绕（最多 8 个） -->
      <view v-if="mode !== 'WHEEL'" class="lt-square">
        <view
          v-for="cell in 9"
          :key="cell"
          class="lt-cell"
          :class="{ center: cell === 4, active: activeCell === cell }"
        >
          <template v-if="cell === 4">
            <text class="lt-go" @tap.stop="startDraw">{{ running ? '···' : '抽奖' }}</text>
            <text class="lt-go-cost">-{{ cost }}</text>
          </template>
          <template v-else-if="prizeAtCell(cell)">
            <text class="lt-prize-name">{{ prizeAtCell(cell)?.name }}</text>
            <text class="lt-prize-pts">{{ prizeLabel(prizeAtCell(cell)!) }}</text>
          </template>
          <template v-else>
            <text class="lt-prize-empty">—</text>
          </template>
        </view>
      </view>

      <!-- 圆盘：扇区颜色/文字按奖项配置，指针固定在正上方 -->
      <view v-else class="lt-wheel-wrap">
        <view class="lt-pointer" />
        <view class="lt-wheel" :style="{ transform: `rotate(${rotation}deg)`, background: wheelGradient }">
          <text
            v-for="(p, i) in prizes"
            :key="i"
            class="lt-wheel-label"
            :style="labelStyle(i)"
          >{{ p.name }}</text>
        </view>
        <view class="lt-hub" :class="{ running }" @tap.stop="startDraw">
          <text class="lt-hub-text">{{ running ? '···' : 'GO' }}</text>
        </view>
      </view>

      <view v-if="result" class="lt-result">🎉 恭喜抽中：{{ result.name }}</view>
      <text v-if="remaining <= 0 && !running" class="lt-tip">今日抽奖次数已用完</text>
      <text class="lt-close-btn" @tap.stop="close">关闭</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { forumDrawLottery, type PrizeVO } from '@/services/forum-api'

const props = defineProps<{
  visible: boolean
  mode: 'SQUARE' | 'WHEEL'
  prizes: PrizeVO[]
  cost: number
  remaining: number
}>()
const emit = defineEmits<{
  close: []
  drawn: [res: { index: number; prize: PrizeVO; remaining: number }]
}>()

// 九宫格外圈顺时针位置（grid 编号 1-9，中心 5 为按钮）
const RING = [1, 2, 3, 6, 9, 8, 7, 4]
const running = ref(false)
const activeCell = ref(-1)
const rotation = ref(0)
const result = ref<PrizeVO | null>(null)
const timers: ReturnType<typeof setTimeout>[] = []

const cellPrize = computed(() => {
  const map = new Map<number, PrizeVO>()
  props.prizes.forEach((p, i) => { if (i < RING.length) map.set(RING[i], p) })
  return map
})
function prizeAtCell(cell: number): PrizeVO | null {
  return cellPrize.value.get(cell) || null
}
function prizeLabel(p: PrizeVO): string {
  return p.prizeType === 'GIFT' ? (p.giftName || p.name) : `+${p.points || 0} 积分`
}

const wheelGradient = computed(() => {
  const n = props.prizes.length
  if (!n) return 'var(--bg-soft)'
  const step = 360 / n
  const stops = props.prizes.map((p, i) => {
    const color = p.color || (i % 2 ? '#2f54eb' : '#722ed1')
    return `${color} ${(i * step).toFixed(3)}deg ${((i + 1) * step).toFixed(3)}deg`
  }).join(',')
  return `conic-gradient(from 0deg, ${stops})`
})
function labelStyle(i: number) {
  const n = props.prizes.length || 1
  const angle = ((i + 0.5) * 360 / n) * Math.PI / 180
  return {
    left: `${50 + 32 * Math.sin(angle)}%`,
    top: `${50 - 32 * Math.cos(angle)}%`,
  }
}

function later(fn: () => void, ms: number) {
  timers.push(setTimeout(fn, ms))
}
function clearTimers() {
  while (timers.length) clearTimeout(timers.pop()!)
}

function finish(res: { index: number; prize: PrizeVO; remaining: number }) {
  result.value = res.prize
  running.value = false
  emit('drawn', res)
  uni.showToast({ title: `抽中：${res.prize?.name || '奖品'}`, icon: 'none' })
}

/** 九宫格跑马灯：沿有效奖项格顺时针循环，减速后停在后端 index 对应的格子。 */
function runSquare(target: number, done: () => void) {
  const n = props.prizes.length
  if (!n) { done(); return }
  const total = n * 3 + target // 至少 3 圈，最后一步落在目标格
  let step = 0
  const tick = () => {
    activeCell.value = RING[step % n]
    step++
    if (step > total) { done(); return }
    const left = total - step
    const delay = left > n * 1.5 ? 70 : left > n ? 110 : left > 4 ? 180 : 300
    later(tick, delay)
  }
  tick()
}

/** 圆盘旋转：累计角度顺时针转 ≥4 圈，末尾对准 index 扇区中心。 */
function spinWheel(target: number, done: () => void) {
  const n = props.prizes.length
  if (!n) { done(); return }
  const aim = -((target + 0.5) * 360 / n) // 目标扇区中心需回到指针(正上方)
  const base = rotation.value + 360 * 4
  const normalize = ((base - aim) % 360 + 360) % 360
  rotation.value = base - normalize
  later(done, 3100)
}

async function startDraw() {
  if (running.value || props.remaining <= 0 || !props.prizes.length) return
  running.value = true
  result.value = null
  activeCell.value = -1
  try {
    const res = await forumDrawLottery()
    const done = () => finish(res)
    if (props.mode === 'WHEEL') spinWheel(res.index, done)
    else runSquare(res.index, done)
  } catch (e) {
    running.value = false
    uni.showToast({ title: (e as Error)?.message || '抽奖失败', icon: 'none' })
  }
}

function close() {
  if (running.value) return
  emit('close')
}
watch(() => props.visible, (open) => {
  if (!open) {
    clearTimers()
    running.value = false
    activeCell.value = -1
    rotation.value = 0
    result.value = null
  }
})
onUnmounted(clearTimers)
</script>

<style scoped>
.lt-mask {
  position: fixed; left: 0; right: 0; top: 0; bottom: 0; z-index: 1000;
  background: rgba(0, 0, 0, 0.62); display: flex; align-items: center; justify-content: center;
  padding: 40rpx;
}
.lt-dialog {
  width: 100%; box-sizing: border-box; background:var(--bg-card); border-radius:24rpx;
  padding: 32rpx 28rpx 28rpx; box-shadow: 0 12rpx 48rpx rgba(0, 0, 0, 0.3);
}
.lt-head { display: flex; align-items: center; justify-content: space-between; }
.lt-title { font-size: 32rpx; font-weight: 700; color:var(--text-1); }
.lt-close { font-size: 44rpx; line-height: 44rpx; color:var(--text-5); padding: 0 8rpx; }
.lt-sub { display: block; font-size: 23rpx; color:var(--text-4); margin-top: 10rpx; }

.lt-square {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 12rpx; margin-top: 26rpx;
}
.lt-cell {
  min-height: 150rpx; box-sizing: border-box; border-radius:16rpx;
  background:var(--bg-soft); border:2rpx solid var(--line);
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8rpx;
  padding: 10rpx; transition: transform 0.12s, box-shadow 0.12s;
}
.lt-cell.active {
  transform: scale(1.04); box-shadow: 0 0 0 4rpx #2f54eb inset; background:var(--tint-brand);
}
.lt-cell.center {
  background:var(--primary); border-color:var(--primary);
  border-radius:20rpx;
}
.lt-go { font-size: 32rpx; font-weight: 700; color:#fff; }
.lt-go-cost { font-size: 20rpx; color:rgba(255, 255, 255, 0.85); }
.lt-prize-name { font-size: 24rpx; font-weight: 600; color:var(--text-1); text-align: center; line-height: 1.3; }
.lt-prize-pts { font-size: 21rpx; color:var(--warning); }
.lt-prize-empty { font-size: 26rpx; color:var(--text-5); }

.lt-wheel-wrap { position: relative; width: 560rpx; max-width: 100%; height: 560rpx; margin: 26rpx auto 0; }
.lt-pointer {
  position: absolute; z-index: 3; left: 50%; top: -6rpx; transform: translateX(-50%);
  width: 0; height: 0; border-left: 20rpx solid transparent; border-right: 20rpx solid transparent;
  border-top: 40rpx solid #e5484d;
}
.lt-wheel {
  position: absolute; left: 0; top: 0; width: 100%; height: 100%; border-radius: 50%;
  box-shadow: 0 0 0 8rpx var(--bg-card), 0 0 0 12rpx var(--line);
  transition: transform 3s cubic-bezier(0.15, 0.9, 0.2, 1);
}
.lt-wheel-label {
  position: absolute; transform: translate(-50%, -50%); width: 150rpx; text-align: center;
  font-size: 21rpx; font-weight: 600; color:#fff; text-shadow: 0 1rpx 3rpx rgba(0, 0, 0, 0.55);
  line-height: 1.2;
}
.lt-hub {
  position: absolute; z-index: 4; left: 50%; top: 50%; transform: translate(-50%, -50%);
  width: 132rpx; height: 132rpx; border-radius: 50%; background:var(--bg-card);
  border:6rpx solid var(--primary); display: flex; align-items: center; justify-content: center;
  box-shadow: 0 4rpx 16rpx rgba(0, 0, 0, 0.2);
}
.lt-hub.running { opacity: 0.8; }
.lt-hub-text { font-size: 32rpx; font-weight: 700; color:var(--primary); }

.lt-result { margin-top: 22rpx; font-size: 27rpx; font-weight: 600; color:var(--warning); text-align: center; }
.lt-tip { display: block; margin-top: 14rpx; font-size: 22rpx; color:var(--text-5); text-align: center; }
.lt-close-btn {
  display: block; margin: 24rpx auto 0; text-align: center; font-size: 26rpx; color:var(--text-4);
  padding: 14rpx 40rpx; border:2rpx solid var(--line); border-radius: 36rpx;
}
</style>
