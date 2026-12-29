<script setup lang="ts">
/**
 * 配置驱动的通用单据核对与提交页。
 * 新单据只需在 AI 管理端配置模板（关键词、字段 Schema、提交接口与请求体模板），
 * 悬浮助手即可自动带入本页，无需为每种单据单独写页面或预填代码。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import AiDraftFields from './AiDraftFields.vue'
import { consumeAiDraft, type AiDraftPayload, type DraftFieldLike } from '../utils/aiDraft'
import { currentAccessToken, tokenForApiPath } from '../utils/aiAuth'

interface TemplateConfig {
  tplKey: string
  label: string
  formTitle: string
  formSystem: string
  app: string
  formRoute: string
  submitMethod?: string
  submitUrl?: string
  submitBodyTemplate?: string
  fieldsSchema: DraftFieldLike[]
  checks: string[]
}

/** 共享目录不直接依赖各应用的 antd 包，用轻量提示条反馈操作结果。 */
function notify(kind: 'success' | 'error' | 'info', text: string) {
  const el = document.createElement('div')
  el.textContent = text
  el.style.cssText = `position:fixed;top:24px;left:50%;transform:translateX(-50%);z-index:9999;`
    + `padding:9px 16px;border-radius:6px;font-size:13px;box-shadow:0 4px 16px rgba(0,0,0,.15);`
    + `background:${kind === 'error' ? '#fff1f0' : kind === 'success' ? '#f6ffed' : '#e6f4ff'};`
    + `color:${kind === 'error' ? '#cf1322' : kind === 'success' ? '#389e0d' : '#0958d9'};`
    + `border:1px solid ${kind === 'error' ? '#ffa39e' : kind === 'success' ? '#b7eb8f' : '#91caff'};`
  document.body.appendChild(el)
  window.setTimeout(() => el.remove(), 2800)
}

const loading = ref(true)
const error = ref('')
const submitting = ref(false)
const submitted = ref(false)
const template = ref<TemplateConfig | null>(null)
const payload = ref<AiDraftPayload | null>(null)
const values = reactive<Record<string, string>>({})

const schema = computed<DraftFieldLike[]>(() => template.value?.fieldsSchema || [])
const canSubmit = computed(() => !!(template.value?.submitUrl || '').trim())
const homeUrl = computed(() => {
  const u = new URL(window.location.href)
  u.search = ''
  return u.toString()
})
function goHome() {
  window.location.href = homeUrl.value
}

async function apiJson<T>(path: string, token: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
      ...(init?.headers || {})
    }
  })
  const body = await res.json().catch(() => ({}))
  if (!res.ok || (typeof body?.code === 'number' && body.code !== 0)) {
    throw new Error(body?.message || `请求失败（HTTP ${res.status}）`)
  }
  return body?.data as T
}

/** 渲染请求体模板：{{fieldKey}} 字符串值，{{n:fieldKey}} 数字，{{b:fieldKey}} 布尔。 */
function renderBody(tpl: string, byKey: Record<string, string>): string {
  const rendered = tpl.replace(/\{\{\s*([nb]?:)?([A-Za-z0-9_.-]+)\s*\}\}/g, (_, mode: string | undefined, key: string) => {
    const raw = byKey[key] ?? ''
    if (mode === 'n:') return String(Number(raw) || 0)
    if (mode === 'b:') return raw === 'true' || raw === '1' ? 'true' : 'false'
    return String(raw).replace(/\\/g, '\\\\').replace(/"/g, '\\"').replace(/\n/g, '\\n').replace(/\r/g, '')
  })
  JSON.parse(rendered)
  return rendered
}

function byFieldKey(): Record<string, string> {
  const out: Record<string, string> = {}
  for (const f of schema.value) {
    let v = values[f.label] ?? ''
    // 动态下拉按展示名映射回业务值（字典编码、员工ID、组织编码等）
    if (f.type === 'select' && f.optionItems?.length && v) {
      const hit = f.optionItems.find(i => i.label === v || i.value === v)
      if (hit) v = hit.value
    }
    out[f.fieldKey || f.label] = v
  }
  return out
}

async function submitForm() {
  const tpl = template.value
  if (!tpl || !canSubmit.value) return
  for (const f of schema.value) {
    if (f.required && !(values[f.label] || '').trim()) {
      notify('error', `请填写${f.label}`)
      return
    }
  }
  submitting.value = true
  try {
    const byKey = byFieldKey()
    const body = renderBody(
      (tpl.submitBodyTemplate || '').trim() || JSON.stringify(byKey),
      byKey
    )
    const url = (tpl.submitUrl || '').trim()
    const method = (tpl.submitMethod || 'POST').toUpperCase()
    const data = await apiJson<unknown>(url, tokenForApiPath(url), { method, body })
    const recordId = payload.value?.recordId
    if (recordId) {
      await apiJson<void>(`/api/ai/assistant/drafts/${encodeURIComponent(recordId)}/submitted`, currentAccessToken(), {
        method: 'POST', body: '{}'
      }).catch(() => {})
    }
    submitted.value = true
    notify('success', '单据已提交至原业务服务')
    console.info('AI 通用表单提交成功', { tplKey: tpl.tplKey, url, data })
  } catch (e: any) {
    notify('error', e?.message || '提交失败，请检查字段或登录状态')
  } finally {
    submitting.value = false
  }
}

async function copyJson() {
  try {
    await navigator.clipboard.writeText(JSON.stringify(byFieldKey(), null, 2))
    notify('success', '草稿字段已复制，可粘贴到原业务表单')
  } catch {
    notify('info', '浏览器未授权剪贴板，请手动复制')
  }
}

onMounted(async () => {
  const url = new URL(window.location.href)
  const tplKey = url.searchParams.get('aiForm') || ''
  payload.value = consumeAiDraft()
  if (!tplKey) {
    error.value = '缺少单据模板标识（aiForm）'
    loading.value = false
    return
  }
  try {
    const list = await apiJson<TemplateConfig[]>('/api/ai/assistant/templates', currentAccessToken())
    const found = list.find(t => t.tplKey === tplKey)
    if (!found) {
      error.value = '未找到对应的单据模板，或模板已停用'
      loading.value = false
      return
    }
    template.value = found
    for (const f of found.fieldsSchema || []) {
      const key = f.fieldKey || f.label
      const v = payload.value?.fields?.[key] ?? payload.value?.fields?.[f.label] ?? ''
      values[f.label] = String(v ?? '')
    }
  } catch (e: any) {
    error.value = e?.message || '加载单据模板失败，请刷新或重新登录'
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="ai-gen-page">
    <div class="ai-gen-card">
      <div class="ai-gen-head">
        <div>
          <div class="ai-gen-kicker">AI 草稿核对 · 配置驱动表单</div>
          <h2 class="ai-gen-title">{{ template?.formTitle || template?.label || '单据核对' }}</h2>
          <div v-if="template?.formSystem" class="ai-gen-sub">{{ template.formSystem }}</div>
        </div>
        <a-button size="small" @click="goHome">返回应用</a-button>
      </div>

      <a-spin v-if="loading" class="ai-gen-spin" />
      <a-result v-else-if="error" status="warning" :title="error">
        <template #extra><a-button type="primary" size="small" @click="goHome">返回应用首页</a-button></template>
      </a-result>
      <a-result v-else-if="submitted" status="success" title="单据已提交" sub-title="数据已提交至原业务服务，审批与校验仍按原流程执行">
        <template #extra><a-button type="primary" size="small" @click="goHome">返回应用首页</a-button></template>
      </a-result>

      <template v-else-if="template">
        <div v-if="template.checks?.length" class="ai-gen-checks">
          <div class="ai-gen-checks-title">核对提示</div>
          <div v-for="(c, i) in template.checks" :key="i" class="ai-gen-check">· {{ c }}</div>
        </div>
        <AiDraftFields :fields="schema" :values="values" @update:values="v => Object.assign(values, v)" />
        <div class="ai-gen-actions">
          <span class="ai-gen-tip">{{ canSubmit ? '请核对字段后提交，最终校验与审批由原业务服务完成' : '该模板尚未配置提交接口，请复制草稿后到原业务系统提交' }}</span>
          <span class="ai-gen-grow" />
          <a-button size="small" @click="copyJson">复制草稿 JSON</a-button>
          <a-button v-if="canSubmit" type="primary" size="small" :loading="submitting" @click="submitForm">提交单据</a-button>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.ai-gen-page { min-height: 100vh; padding: 28px 16px; background: var(--bg-page, #f4f6f9); display: flex; justify-content: center; }
.ai-gen-card { width: 100%; max-width: 760px; background: var(--bg-card, #fff); border: 1px solid var(--border-subtle, #e8ebf0); border-radius: 12px; padding: 22px 24px; box-shadow: 0 6px 24px rgba(0, 0, 0, .06); }
.ai-gen-head { display: flex; align-items: flex-start; gap: 12px; padding-bottom: 16px; border-bottom: 1px solid var(--border-subtle, #e8ebf0); margin-bottom: 16px; }
.ai-gen-kicker { font-size: 11px; color: var(--accent, #1677ff); letter-spacing: .04em; }
.ai-gen-title { margin: 4px 0 2px; font-size: 19px; font-weight: 600; color: var(--text-primary, #1f2329); }
.ai-gen-sub { font-size: 12px; color: var(--muted, #8a9099); }
.ai-gen-spins, .ai-gen-spin { display: block; text-align: center; padding: 48px 0; }
.ai-gen-checks { background: var(--bg-subtle, #f7f9fc); border-left: 3px solid var(--accent, #1677ff); border-radius: 4px; padding: 10px 12px; margin-bottom: 16px; font-size: 12px; color: var(--text-secondary, #4e5969); }
.ai-gen-checks-title { font-weight: 600; margin-bottom: 4px; }
.ai-gen-check { line-height: 1.7; }
.ai-gen-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 20px; padding-top: 14px; border-top: 1px solid var(--border-subtle, #e8ebf0); }
.ai-gen-tip { font-size: 11px; color: var(--muted, #8a9099); }
.ai-gen-grow { flex: 1; }
@media (max-width: 767px) { .ai-gen-card { padding: 16px; } }
</style>
