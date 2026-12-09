<template>
  <div class="dash">
    <a-row :gutter="16">
      <a-col :span="6"><div class="stat"><span>工单总数</span><strong>{{ data.total || 0 }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>待接单</span><strong>{{ data.waiting || 0 }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>处理中</span><strong>{{ data.processing || 0 }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>我的工单</span><strong>{{ data.mine || 0 }}</strong></div></a-col>
    </a-row>
    <div class="panel-card quick">
      <h3>快速入口</h3>
      <a-space>
        <a-button type="primary" @click="router.push('/submit')">提交工单</a-button>
        <a-button @click="router.push('/tickets')">{{ store.permName('service:dashboard:view:my-ticket','我的工单') }}</a-button>
        <a-button v-if="store.can('service:pool:list')" @click="router.push('/pool')">
          {{ store.permName('service:pool:list', '工单池') }}
        </a-button>
        <a-button v-if="store.can('service:catalog:list')" @click="router.push('/catalog')">
          {{ store.permName('service:catalog:list', '服务目录') }}
        </a-button>
      </a-space>
    </div>
  </div>
</template>
<script setup lang="ts">
import { onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { get } from '@/api/app'
import { useUserStore } from '@/stores/user'
const store = useUserStore()
const router = useRouter()
const data = reactive<Record<string, number>>({})
onMounted(async () => {
  try { Object.assign(data, await get<Record<string, number>>('/api/service/tickets/dashboard')) } catch { /* ignore */ }
})
</script>
<style scoped>
.dash { display: flex; flex-direction: column; gap: 16px; }
.stat { display: flex; flex-direction: column; gap: 8px; padding: 18px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
.stat span { color: var(--muted); font-size: 13px; }
.stat strong { font-size: 26px; }
.panel-card { padding: 18px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
h3 { margin: 0 0 14px; font-size: 15px; }
</style>
