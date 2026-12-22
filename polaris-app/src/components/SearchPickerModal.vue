<template>
  <view v-if="visible" class="picker-mask" @tap="close">
    <view class="picker-sheet" @tap.stop>
      <view class="picker-head">
        <text class="picker-title">{{ title }}</text>
        <text class="picker-close" @tap.stop="close">×</text>
      </view>

      <view class="picker-search">
        <input
          class="picker-input"
          :value="keyword"
          :placeholder="placeholder"
          placeholder-class="ph"
          confirm-type="search"
          @input="onInput"
          @confirm="doSearch"
        />
        <text class="picker-search-btn" @tap.stop="doSearch">搜索</text>
      </view>

      <view v-if="filters && filters.length" class="picker-filters">
        <text
          v-for="f in filters"
          :key="f.value"
          class="picker-filter"
          :class="{ active: f.value === activeFilter }"
          @tap.stop="emit('filter', f.value)"
        >{{ f.label }}</text>
      </view>

      <scroll-view scroll-y class="picker-list">
        <view v-if="loading" class="picker-state">正在查询…</view>
        <view v-else-if="!options.length" class="picker-state">{{ emptyText }}</view>
        <view v-else>
          <view
            v-for="opt in options"
            :key="opt.id"
            class="picker-item"
            :class="{ picked: isPicked(opt.id) }"
            @tap.stop="choose(opt)"
          >
            <view class="picker-item-main">
              <view class="picker-item-title">{{ opt.title }}</view>
              <view v-if="opt.subtitle" class="picker-item-sub">{{ opt.subtitle }}</view>
            </view>
            <text class="picker-check">{{ isPicked(opt.id) ? '✓' : multiple ? '＋' : '' }}</text>
          </view>
        </view>
      </scroll-view>

      <view v-if="multiple" class="picker-footer">
        <text class="picker-cancel" @tap.stop="close">取消</text>
        <text class="picker-confirm" @tap.stop="confirm">确定（{{ draftIds.length }}）</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

interface SearchPickerOption {
  id: string
  title: string
  subtitle?: string
}

const props = withDefaults(defineProps<{
  visible: boolean
  title: string
  placeholder?: string
  emptyText?: string
  options: SearchPickerOption[]
  selectedIds?: string[]
  multiple?: boolean
  loading?: boolean
  initialKeyword?: string
  filters?: Array<{ value: string; label: string }>
  activeFilter?: string
}>(), {
  placeholder: '输入关键词搜索',
  emptyText: '没有找到匹配内容',
  selectedIds: () => [],
  multiple: false,
  loading: false,
  initialKeyword: '',
  filters: () => [],
  activeFilter: '',
})

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'search', keyword: string): void
  (e: 'filter', value: string): void
  (e: 'confirm', ids: string[]): void
}>()

const keyword = ref(props.initialKeyword)
const draftIds = ref<string[]>([])

watch(() => props.visible, (visible) => {
  if (!visible) return
  keyword.value = props.initialKeyword
  draftIds.value = [...props.selectedIds]
})

function onInput(e: Event) {
  const detailValue = (e as { detail?: { value?: string } }).detail?.value
  const targetValue = (e.target as HTMLInputElement | null)?.value
  keyword.value = detailValue ?? targetValue ?? ''
}

function doSearch() {
  emit('search', keyword.value.trim())
}

function isPicked(id: string): boolean {
  return draftIds.value.includes(id)
}

function choose(opt: SearchPickerOption) {
  if (!props.multiple) {
    emit('confirm', [opt.id])
    return
  }
  const i = draftIds.value.indexOf(opt.id)
  if (i >= 0) draftIds.value.splice(i, 1)
  else draftIds.value.push(opt.id)
}

function confirm() {
  emit('confirm', [...draftIds.value])
}

function close() {
  emit('close')
}
</script>

<style scoped>
.picker-mask {
  position: fixed; left: 0; right: 0; top: 0; bottom: 0; z-index: 100;
  display: flex; align-items: flex-end; justify-content: center;
  background:rgba(15, 23, 42, 0.45);
}
.picker-sheet {
  width: 100%; max-height: 86vh; box-sizing: border-box;
  display: flex; flex-direction: column;
  background:var(--bg-card); border-radius:28rpx 28rpx 0 0;
  padding: 28rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
}
.picker-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 22rpx; }
.picker-title { font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.picker-close { font-size: 44rpx; line-height: 44rpx; color:var(--text-5); padding: 0 8rpx; }

.picker-search { display: flex; align-items: center; gap: 16rpx; }
.picker-input {
  flex: 1; min-height: 76rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:38rpx;
  padding: 14rpx 24rpx; font-size: 28rpx; color:var(--text-1);
}
.ph { color:var(--text-5); }
.picker-search-btn { color:var(--primary); font-size: 28rpx; font-weight: 600; white-space: nowrap; padding: 0 6rpx; }
.picker-filters { display: flex; gap: 14rpx; margin-top: 18rpx; }
.picker-filter {
  font-size: 24rpx; color:var(--text-4); padding: 10rpx 24rpx;
  border:2rpx solid var(--line); border-radius:26rpx;
}
.picker-filter.active {
  color:var(--primary); border-color:var(--line-brand); background:var(--tint-brand); font-weight: 600;
}

.picker-list { flex: 1; min-height: 200rpx; max-height: 52vh; margin-top: 20rpx; }
.picker-state {
  min-height: 240rpx; display: flex; align-items: center; justify-content: center;
  font-size: 26rpx; color:var(--text-5); text-align: center;
}
.picker-item {
  display: flex; align-items: center; gap: 16rpx;
  padding: 20rpx; margin-bottom: 12rpx;
  border:2rpx solid var(--line); border-radius:20rpx; background:var(--bg-card);
}
.picker-item.picked { border-color:var(--primary); background:var(--tint-brand); }
.picker-item-main { flex: 1; min-width: 0; }
.picker-item-title { font-size: 28rpx; color:var(--text-1b); font-weight: 600; line-height: 1.4; }
.picker-item-sub { font-size: 22rpx; color:var(--text-5); margin-top: 8rpx; line-height: 1.5; }
.picker-check { width: 40rpx; text-align: right; color:var(--primary); font-size: 28rpx; font-weight: 600; }

.picker-footer {
  display: flex; align-items: center; justify-content: flex-end; gap: 20rpx;
  padding-top: 20rpx; border-top:2rpx solid var(--line);
}
.picker-cancel, .picker-confirm { font-size: 28rpx; padding: 16rpx 28rpx; border-radius:20rpx; }
.picker-cancel { color:var(--text-4); background:var(--bg-fill); }
.picker-confirm { color:var(--on-accent); background:var(--primary); font-weight: 600; }
</style>
