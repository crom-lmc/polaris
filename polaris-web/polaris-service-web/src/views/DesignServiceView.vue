<template>
  <div class="design-view">
    <ServiceDesignLike :section="section" @navigate="onNavigate" />
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ServiceDesignLike from '@/components/ServiceDesignLike.vue'
import { bootstrapServiceData } from '@/data/serviceRuntime'

const route = useRoute()
const router = useRouter()

const SECTION_BY_PATH: Record<string, string> = {
  '/dashboard': 'dashboard',
  '/catalog': 'catalog',
  '/submit': 'submit',
  '/tickets': 'my-tickets',
  '/detail': 'ticket-detail',
  '/pool': 'ticket-pool',
  // 接单处理是工单池的内部处理详情 section，不是独立菜单。
  '/handle': 'handle',
  '/stats': 'basic-stats',
  '/rules': 'dispatch',
  '/satisfaction': 'satisfaction',
  '/faqs': 'faq',
  '/todos': 'unified-todo'
}
const PATH_BY_SECTION: Record<string, string> = {
  dashboard: '/dashboard',
  catalog: '/catalog',
  catalogConfig: '/catalog',
  'catalog-config': '/catalog',
  submit: '/submit',
  'my-tickets': '/tickets',
  tickets: '/tickets',
  'ticket-detail': '/detail',
  detail: '/detail',
  'ticket-pool': '/pool',
  pool: '/pool',
  handle: '/handle',
  'basic-stats': '/stats',
  stats: '/stats',
  sla: '/rules',
  dispatch: '/rules',
  rules: '/rules',
  satisfaction: '/satisfaction',
  'to-knowledge': '/tickets',
  reports: '/stats',
  faq: '/faqs',
  faqs: '/faqs',
  'cross-org': '/todos',
  'unified-todo': '/todos',
  todos: '/todos'
}

const section = computed(() => SECTION_BY_PATH[route.path] || 'dashboard')
let booted = false
onMounted(() => {
  if (booted) return
  booted = true
  void bootstrapServiceData()
})

function onNavigate(target: string, ticketId?: string) {
  const path = PATH_BY_SECTION[target] || '/dashboard'
  // 详情/处理页把工单号写进 URL query，强刷后可从地址栏恢复当前工单；离开时清掉，避免残留。
  const query = ticketId && ['ticket-detail', 'handle'].includes(target) ? { ticket: ticketId } : undefined
  const nextTicket = String(query?.ticket || '')
  const curTicket = String(route.query.ticket || '')
  if (path !== route.path || curTicket !== nextTicket) void router.push({ path, query })
}
</script>
<style scoped>
.design-view { height: 100%; min-height: 0; overflow: hidden; }
</style>
