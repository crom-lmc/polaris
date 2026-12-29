<script setup lang="ts">
/** 按源系统原文件格式展示 AI 命中的文档原文，并提供源文件直达入口。 */
export interface AiDocumentVO {
  sourceKey: string
  sourceId: string
  title: string
  location: string
  aclTags: string
  contentType: string
  content: string
  sourceUrl: string
  meta: string[]
  fileIds: string[]
}
defineProps<{ doc: AiDocumentVO; fixedHeight?: string }>()
</script>

<template>
  <div class="ai-doc-wrap" :style="fixedHeight ? { height: fixedHeight } : undefined">
    <div class="ai-doc-bar">
      <div class="ai-doc-bar-left">
        <span class="ai-doc-badge">{{ doc.sourceKey === 'wiki' ? '知识库原文' : doc.sourceKey === 'cms' ? 'CMS 原文' : '原文' }}</span>
        <span class="ai-doc-title">{{ doc.title }}</span>
        <span v-if="doc.aclTags" class="ai-doc-acl">{{ doc.aclTags }}</span>
      </div>
      <a v-if="doc.sourceUrl" class="ai-doc-open" :href="doc.sourceUrl" target="_blank" rel="noopener">打开源文件 ↗</a>
    </div>
    <div v-if="doc.meta?.length || doc.fileIds?.length" class="ai-doc-meta">
      <span v-for="(m, i) in doc.meta" :key="i">{{ m }}</span>
      <span v-if="doc.fileIds?.length">附件：{{ doc.fileIds.length }} 个（{{ doc.fileIds.join('、') }}）</span>
    </div>
    <div class="ai-doc-body kb-rich-body">
      <!-- 原文为源系统已审核的富文本，沿用知识库成品文档套版样式 -->
      <div v-if="doc.contentType === 'MARKDOWN' || doc.contentType === 'TEXT'" class="ai-doc-plain">{{ doc.content }}</div>
      <div v-else class="ai-doc-paper" v-html="doc.content" />
    </div>
  </div>
</template>

<style scoped>
.ai-doc-wrap {
  margin-top: 10px; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 8px;
  background: var(--panel-bg, var(--card-bg, #fff)); overflow: hidden;
  display: flex; flex-direction: column;
}
.ai-doc-bar {
  flex: 0 0 auto;
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 10px 14px; border-bottom: 1px solid var(--border-subtle, #eef0f4);
  background: var(--header-bg, #f7f8fa);
}
.ai-doc-bar-left { display: flex; align-items: center; gap: 8px; min-width: 0; flex-wrap: wrap; }
.ai-doc-badge {
  font-size: 11px; padding: 1px 6px; border-radius: 4px; white-space: nowrap;
  background: rgba(47, 84, 235, 0.1); color: var(--brand, #2f54eb);
}
.ai-doc-title { font-size: 13px; font-weight: 600; color: var(--header-text, var(--text-base, #1f2329)); }
.ai-doc-acl { font-size: 11px; color: var(--muted, #8a9099); }
.ai-doc-open { font-size: 12px; color: var(--brand, #2f54eb); white-space: nowrap; cursor: pointer; }
.ai-doc-meta {
  flex: 0 0 auto;
  display: flex; gap: 12px; flex-wrap: wrap; padding: 8px 14px;
  font-size: 11px; color: var(--muted, #8a9099); border-bottom: 1px solid var(--border-subtle, #eef0f4);
}
.ai-doc-body { flex: 1 1 auto; min-height: 0; padding: 12px 20px 20px; overflow: auto; text-align: left; }
.ai-doc-plain { font-size: 13px; line-height: 1.9; white-space: pre-wrap; color: var(--text-base, #1f2329); }
/* 与 AI 回复统一左对齐，不做居中块 */
.ai-doc-body :deep(.doc-paper) { max-width: 720px; margin: 0; padding: 8px 4px 16px; color: var(--text-base, #1f2329); text-align: left; }
.ai-doc-body :deep(.doc-title) { text-align: left; font-size: 22px; font-weight: 700; letter-spacing: 3px; margin: 12px 0 24px; }
.ai-doc-body :deep(.doc-banner) {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  min-height: 90px; padding: 16px 20px; margin: 0 0 16px; border-radius: 10px;
  background: linear-gradient(120deg, #eef3ff 0%, #dce9ff 100%);
}
.ai-doc-body :deep(.doc-banner-title) { font-size: 20px; font-weight: 700; color: #1f2329; }
.ai-doc-body :deep(.doc-card) {
  border: 1px solid var(--border-subtle, #e5e6eb); border-left: 3px solid var(--brand, #2f54eb);
  border-radius: 8px; padding: 10px 14px; margin: 0 0 18px; background: var(--panel-bg, #fff);
}
.ai-doc-body :deep(.doc-kv) { margin: 3px 0; font-size: 13px; line-height: 1.9; }
.ai-doc-body :deep(.doc-k) { display: inline-block; min-width: 52px; color: var(--muted, #8a9099); }
.ai-doc-body :deep(.doc-v) { color: var(--brand, #2f54eb); }
.ai-doc-body :deep(.doc-section) {
  margin: 18px 0 8px; font-size: 14px; font-weight: 700; color: var(--brand, #2f54eb);
  padding-left: 8px; border-left: 4px solid var(--brand, #2f54eb);
}
.ai-doc-body :deep(.doc-text) { margin: 8px 0; text-indent: 2em; font-size: 13px; line-height: 1.9; }
.ai-doc-body :deep(.doc-note) { margin: 14px 0; padding: 10px 12px; border-radius: 6px; background: var(--header-bg, #f7f8fa); color: var(--text-secondary, #4e5969); font-size: 12px; }
.ai-doc-body :deep(.doc-sign), .ai-doc-body :deep(.doc-date) { margin: 20px 0 4px; text-align: left; font-size: 12px; }
.ai-doc-body :deep(p), .ai-doc-body :deep(li), .ai-doc-body :deep(h1), .ai-doc-body :deep(h2), .ai-doc-body :deep(h3) { color: var(--text-base, #1f2329); }
.ai-doc-body :deep(p) { font-size: 13px; line-height: 1.9; }
.ai-doc-body :deep(table) { border-collapse: collapse; width: 100%; font-size: 12px; }
.ai-doc-body :deep(th), .ai-doc-body :deep(td) { border: 1px solid var(--border-subtle, #eef0f4); padding: 6px 8px; text-align: left; }
</style>
