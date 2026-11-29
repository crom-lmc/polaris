<script setup lang="ts">
/**
 * 审批详情只读附件链接列表：把服务端签好的临时 URL 渲染成可点链接。
 * API 无关——链接由调用方从后端 attachmentUrls 传入，组件不调任何应用 API。
 */
interface Link {
  fileId: string
  name: string
  url?: string | null
}
const props = withDefaults(defineProps<{
  links?: Link[]
  /** 签名全部不可用时的降级文案前缀，通常传「N 个附件」 */
  fallback?: string
}>(), { links: () => [], fallback: '' })
</script>

<template>
  <span v-if="props.links.length" class="att-links">
    <template v-for="item in props.links" :key="item.fileId">
      <a v-if="item.url" :href="item.url" target="_blank" rel="noopener" :title="item.fileId">{{ item.name }}</a>
      <span v-else class="att-fallback" :title="item.fileId">{{ item.name }}（链接不可用）</span>
    </template>
  </span>
  <span v-else class="att-empty">{{ props.fallback || '无附件' }}</span>
</template>

<style scoped>
.att-links { display: inline-flex; flex-wrap: wrap; gap: 10px; }
.att-links a { color: var(--color-primary, #1677ff); text-decoration: none; }
.att-fallback, .att-empty { color: var(--muted, #8c93a1); }
</style>
