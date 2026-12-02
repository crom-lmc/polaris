<template>
  <div class="catalog">
    <div class="panel-card">
      <h3>服务分类（settings 字典）</h3>
      <a-table row-key="value" :columns="catColumns" :data-source="catalog.categories || []" :pagination="false" size="small" />
    </div>
    <div class="panel-card">
      <h3>服务事项（事项编码按分类前缀联动）</h3>
      <a-table row-key="value" :columns="itemColumns" :data-source="catalog.items || []" :pagination="false" size="small" />
    </div>
  </div>
</template>
<script setup lang="ts">
import { onMounted, reactive } from 'vue'
import { get } from '@/api/app'
const catalog = reactive<{ categories: Array<Record<string, any>>; items: Array<Record<string, any>> }>({ categories: [], items: [] })
const catColumns = [{ title: '编码', dataIndex: 'value', width: 120 }, { title: '名称', dataIndex: 'label' }]
const itemColumns = [
  { title: '事项编码', dataIndex: 'value', width: 140 },
  { title: '事项名称', dataIndex: 'label', width: 180 },
  { title: '分类', dataIndex: 'category', width: 120 },
  { title: '字典备注', dataIndex: 'remark', ellipsis: true }
]
onMounted(async () => {
  try { Object.assign(catalog, await get('/api/service/catalog')) } catch { /* ignore */ }
})
</script>
<style scoped>
.catalog { display: flex; flex-direction: column; gap: 16px; }
.panel-card { padding: 16px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
h3 { margin: 0 0 14px; font-size: 15px; }
</style>
