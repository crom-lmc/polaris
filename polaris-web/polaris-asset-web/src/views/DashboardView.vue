<template>
  <div class="dash">
    <a-row :gutter="16">
      <a-col :span="6"><div class="stat"><span>资产卡片</span><strong>{{ data.cardCount || 0 }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>台账原值</span><strong>¥{{ Number(data.gross || 0).toLocaleString() }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>闲置资产</span><strong>{{ data.idle || 0 }}</strong></div></a-col>
      <a-col :span="6"><div class="stat"><span>使用中</span><strong>{{ data.inUse || 0 }}</strong></div></a-col>
    </a-row>
    <div class="panel-card quick">
      <h3>快速入口</h3>
      <a-space>
        <a-button type="primary" @click="router.push('/cards')">资产卡片</a-button>
        <a-button @click="router.push('/inbounds')">{{ store.permName('asset:inbound:list','入库管理') }}</a-button>
        <a-button @click="router.push('/uses')">{{ store.permName('asset:use:list:return','领用归还') }}</a-button>
        <a-button v-if="store.can('asset:reconcile:list')" @click="router.push('/reconcile')">
          {{ store.permName('asset:reconcile:list', '账实核对') }}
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
const data = reactive<Record<string, any>>({})
onMounted(async () => {
  try { Object.assign(data, await get('/api/asset/dashboard')) } catch { /* ignore */ }
})
</script>
<style scoped>
.dash { display: flex; flex-direction: column; gap: 16px; }
.stat { display: flex; flex-direction: column; gap: 8px; padding: 18px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
.stat span { color: var(--muted); font-size: 13px; }
.stat strong { font-size: 24px; }
.panel-card { padding: 18px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
h3 { margin: 0 0 14px; font-size: 15px; }
</style>
