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
  '/duties': 'duties',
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
  duties: '/duties',
  duty: '/duties',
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

function onNavigate(target: string) {
  const path = PATH_BY_SECTION[target] || '/dashboard'
  if (path !== route.path) void router.push(path)
}
</script>
<style scoped>
.design-view { height: 100%; min-height: 0; overflow: hidden; }
</style>
