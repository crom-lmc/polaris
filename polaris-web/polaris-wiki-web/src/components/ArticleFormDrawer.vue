<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import {
  createArticle, fetchMyProfile, fetchOrgTree, listDirTree, listTemplateOptions, buildDirTree,
  updateArticle, uploadAttachment, submitArticle, changeArticleStatus,
  type ArticleSave, type ArticleVO, type DirVO, type ProfileVO, type TemplateVO
} from '@/api/wiki'
import { CONTENT_TYPES, useWikiDicts } from '@/composables/useWikiDicts'
import { useApprovalSwitch } from '@/composables/useApprovalSwitch'
import AttachmentUpload from '@shared/components/AttachmentUpload.vue'
import OrgPickerModal from '@/components/OrgPickerModal.vue'
import WikiRichEditor from '@/components/WikiRichEditor.vue'
import WikiMarkdownEditor from '@/components/WikiMarkdownEditor.vue'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import { buildOrgTree, type OrgTreeNode } from '@/utils/orgTree'

/** 新建/编辑知识：公开目录与授权组织分轨，保存后可从列表提交审批。 */
const props = withDefaults(defineProps<{
  open: boolean
  editing?: ArticleVO | null
  view: 'public' | 'scoped'
}>(), { editing: null })

const emit = defineEmits<{ (e: 'update:open', v: boolean): void; (e: 'saved', id: string): void }>()

const store = useUserStore()
const theme = useThemeStore()
const dicts = useWikiDicts()
const approvalSwitch = useApprovalSwitch()
const visible = computed({
  get: () => props.open,
  set: (v: boolean) => emit('update:open', v)
})

const isPublicView = computed(() => props.view === 'public')
const isFile = computed(() => ['PDF', 'EXCEL', 'PPT', 'WORD'].includes(form.contentType))
const accept = computed(() => ({
  PDF: '.pdf', EXCEL: '.xls,.xlsx', PPT: '.ppt,.pptx', WORD: '.doc,.docx'
} as Record<string, string>)[form.contentType] || '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx')

const loading = ref(false)
const dirs = ref<DirVO[]>([])
const orgs = ref<OrgTreeNode[]>([])
const templates = ref<TemplateVO[]>([])
const richEditorRef = ref<any>(null)
const profile = ref<ProfileVO | null>(null)
const fileUrls = ref<string[]>([])
const orgPickerOpen = ref(false)

function blankForm(): ArticleSave {
  return {
    title: '', summary: '', content: '', contentType: 'RICH_TEXT', fileIds: [],
    category: '', tags: [], visibility: props.view === 'public' ? 'PUBLIC' : 'ORG',
    dirId: null, orgCode: '', spaceName: '', specifiedOrgs: [], templateName: '', topFlag: 0
  }
}
const form = reactive<ArticleSave>(blankForm())
/** 选模板即载入正文模板到编辑器，之后按普通正文修改，无逐章录入概念。 */
async function onTemplateChange(name: string | undefined) {
  const tpl = templates.value.find((t) => t.name === name)
  if (!tpl) return
  if (tpl.category) form.category = tpl.category
  const markdown = tpl.bodyFormat === 'MARKDOWN'
  form.contentType = markdown ? 'MARKDOWN' : 'RICH_TEXT'
  form.content = tpl.bodyTemplate || ''
  if (!markdown) {
    await nextTick()
    richEditorRef.value?.setTemplateHtml?.(tpl.bodyTemplate || '')
  }
}

const topChecked = computed({
  get: () => form.topFlag === 1,
  set: (v: boolean) => { form.topFlag = v ? 1 : 0 }
})

const dirTreeData = computed(() => buildDirTree(dirs.value).map((n) => toTreeSelect(n)))
function toTreeSelect(n: DirVO): { value: string; title: string; children?: unknown[] } {
  const children = (n.children || []).map(toTreeSelect)
  return { value: n.id, title: n.name, ...(children.length ? { children } : {}) }
}

const orgNameMap = computed(() => {
  const map = new Map<string, string>()
  const walk = (list: OrgTreeNode[]) => {
    for (const n of list) {
      const code = n.raw.code || n.key
      if (code) map.set(code, n.title)
      walk(n.children || [])
    }
  }
  walk(orgs.value)
  return map
})
const orgNames = computed(() => (form.specifiedOrgs || []).map((code) => orgNameMap.value.get(code) || code))
const currentOrgName = computed(() => form.orgCode ? (orgNameMap.value.get(form.orgCode) || form.orgCode) : '')

async function prepare() {
  await dicts.load()
  const tasks: Promise<unknown>[] = [listDirTree().then((r) => { dirs.value = r || [] }).catch(() => {}),
    fetchOrgTree().then((r) => { orgs.value = buildOrgTree(r || []) }).catch(() => {}),
    listTemplateOptions().then((r) => { templates.value = r || [] }).catch(() => {})]
  if (!props.editing && store.can('wiki:article:create')) {
    tasks.push(fetchMyProfile().then((r) => { profile.value = r }).catch(() => {}))
  }
  await Promise.all(tasks)

  if (props.editing) {
    const row = props.editing
    Object.assign(form, blankForm(), {
      title: row.title, summary: row.summary, content: row.content, contentType: row.contentType,
      fileIds: (row.attachments || []).map((a) => a.fileId), category: row.category,
      tags: [...(row.tags || [])], visibility: row.visibility, dirId: row.dirId,
      orgCode: row.orgCode, spaceName: row.spaceName, specifiedOrgs: [...(row.specifiedOrgs || [])],
      templateName: row.templateName || '', topFlag: row.top ? 1 : 0
    })
    fileUrls.value = (row.attachments || []).map((a) => a.url).filter(Boolean)
  } else {
    Object.assign(form, blankForm())
    fileUrls.value = []
    if (profile.value?.deptName && !isPublicView.value) form.spaceName = profile.value.deptName
  }
}

onMounted(() => { void dicts.load(); void approvalSwitch.load() })
watch(() => props.open, async (v) => { if (v) await prepare() })

function onOrgConfirm(value: string | string[]) {
  if (Array.isArray(value)) {
    form.specifiedOrgs = value
    form.orgCode = ''
    form.spaceName = value.map((code) => orgNameMap.value.get(code) || code).join('、')
  } else {
    form.orgCode = value
    form.specifiedOrgs = []
    form.spaceName = orgNameMap.value.get(value) || value
  }
  orgPickerOpen.value = false
}

function toBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || '').split(',')[1] || '')
    reader.onerror = () => reject(new Error('读取文件失败'))
    reader.readAsDataURL(file)
  })
}
async function upload(file: File) {
  const content = await toBase64(file)
  const fileId = await uploadAttachment({
    originalName: file.name, contentType: file.type || 'application/octet-stream', content
  })
  return { fileId, url: '' }
}
function onUploadError(msg: string) { message.error(msg) }

function onContentTypeChange() {
  // 富文本、Markdown、文件三类正文格式互不兼容，切换后清空正文，避免错格式落库
  form.content = ''
}

/** 富文本编辑器空内容会留下 <p><br></p>，需要按可见文本判断 */
function contentIsEmpty(): boolean {
  const raw = (form.content || '').trim()
  if (!raw) return true
  if (form.contentType !== 'RICH_TEXT') return false
  const doc = new DOMParser().parseFromString(raw, 'text/html')
  if (doc.body.querySelector('img,table,ul,ol,video')) return false
  return !(doc.body.textContent || '').replace(/\u00a0/g, ' ').trim()
}

function validate(): string {
  if (!form.title?.trim()) return '请输入知识标题'
  if (!form.category) return '请选择知识分类'
  if (!form.contentType) return '请选择内容形式'
  if (isPublicView.value && !form.dirId) return '请选择公开目录'
  if (!isPublicView.value && form.visibility === 'ORG' && !form.orgCode) return '请选择归属组织'
  if (!isPublicView.value && form.visibility === 'SPECIFIED' && !(form.specifiedOrgs || []).length) return '请选择指定组织'
  if (isFile.value && !(form.fileIds || []).length) return '请上传知识附件'
  if (!isFile.value && contentIsEmpty()) return '请输入知识正文'
  return ''
}

function buildPayload(): ArticleSave {
  const isPublic = isPublicView.value
  return {
    title: form.title.trim(), summary: form.summary || '', content: isFile.value ? '' : (form.content || ''),
    contentType: form.contentType, fileIds: isFile.value ? [...(form.fileIds || [])] : [],
    category: form.category, tags: [...(form.tags || [])],
    visibility: isPublic ? 'PUBLIC' : form.visibility,
    dirId: isPublic ? form.dirId : null,
    orgCode: isPublic ? '' : (form.visibility === 'ORG' ? form.orgCode : ''),
    specifiedOrgs: !isPublic && form.visibility === 'SPECIFIED' ? [...(form.specifiedOrgs || [])] : [],
    spaceName: isPublic ? '' : (form.spaceName || ''),
    templateName: form.templateName || '',
    topFlag: form.topFlag || 0
  }
}

async function save(): Promise<string> {
  const error = validate()
  if (error) { message.warning(error); return '' }
  loading.value = true
  try {
    const payload = buildPayload()
    let id = props.editing?.id || ''
    if (id) await updateArticle(id, payload)
    else id = await createArticle(payload)
    emit('saved', id)
    visible.value = false
    return id
  } finally {
    loading.value = false
  }
}

async function saveAndSubmit() {
  const id = await save()
  if (!id || !store.can('wiki:article:submit')) return
  // 审批关闭时直接发布；开启时才走审批中心
  if (!approvalSwitch.enabled.value) {
    try {
      await changeArticleStatus(id, 'PUBLISHED')
      message.success('已保存并发布')
      emit('saved', id)
    } catch (e: any) {
      message.warning(`已保存，但发布失败：${e?.message || '请稍后重试'}，可在列表中重试`)
    }
    return
  }
  try {
    await submitArticle(id)
    message.success('已保存并提交审批')
  } catch (e: any) {
    message.warning(`已保存，但提交审批失败：${e?.message || '请稍后重试'}，可在列表中重试`)
  }
}
</script>

<template>
  <a-drawer
    v-model:open="visible"
    :title="editing ? '编辑知识' : '新建知识'"
    :width="860"
    placement="right"
    class="drawer-body-flex"
    :footer="null"
    destroy-on-close
  >
    <a-form layout="vertical">
      <a-form-item label="知识标题" required>
        <a-input v-model:value="form.title" maxlength="200" placeholder="请输入知识标题" />
      </a-form-item>
      <a-row :gutter="12">
        <a-col :span="12">
          <a-form-item label="知识分类" required>
            <a-select v-model:value="form.category" placeholder="请选择分类" :options="dicts.categories.value" />
          </a-form-item>
        </a-col>
        <a-col :span="12">
          <a-form-item label="内容形式" required>
            <a-select v-model:value="form.contentType" placeholder="请选择内容形式"
                      :options="CONTENT_TYPES" @change="onContentTypeChange" />
          </a-form-item>
        </a-col>
      </a-row>
      <a-form-item label="摘要">
        <a-textarea v-model:value="form.summary" :rows="2" maxlength="500" placeholder="一句话说明知识适用范围" />
      </a-form-item>

      <a-form-item v-if="isPublicView" label="公开目录" required>
        <a-tree-select
          v-model:value="form.dirId"
          :tree-data="dirTreeData"
          placeholder="请选择公开目录"
          tree-default-expand-all
          allow-clear
        />
      </a-form-item>

      <template v-else>
        <a-form-item label="可见范围" required>
          <a-select v-model:value="form.visibility" :options="dicts.visibilities.value.filter((o) => o.value !== 'PUBLIC')" />
        </a-form-item>
        <a-form-item :label="form.visibility === 'ORG' ? '归属组织' : '指定组织'" required>
          <a-input
            readonly
            :value="form.visibility === 'ORG' ? currentOrgName : orgNames.join('、')"
            placeholder="点击选择组织"
            class="pointer-input"
            @click="orgPickerOpen = true"
          />
        </a-form-item>
        <a-form-item label="归属空间">
          <a-input v-model:value="form.spaceName" placeholder="归属空间名称" />
        </a-form-item>
      </template>

      <a-row :gutter="12">
        <a-col :span="12">
          <a-form-item label="知识模板">
            <a-select v-model:value="form.templateName" allow-clear placeholder="可选"
                      :options="templates.map((t) => ({ value: t.name, label: t.name }))"
                      @change="onTemplateChange" />
          </a-form-item>
        </a-col>
        <a-col :span="12">
          <a-form-item label="标签">
            <a-select v-model:value="form.tags" mode="tags" placeholder="回车添加标签" />
          </a-form-item>
        </a-col>
      </a-row>

      <a-form-item v-if="!isFile" label="知识正文" required>
        <WikiRichEditor
          v-if="form.contentType === 'RICH_TEXT'"
          ref="richEditorRef"
          v-model="form.content"
          :theme="theme.mode"
          placeholder="请输入富文本正文"
        />
        <WikiMarkdownEditor
          v-else
          v-model="form.content"
          :theme="theme.mode"
        />
      </a-form-item>
      <AttachmentUpload
        v-else
        v-model="form.fileIds"
        label="知识附件"
        :required="true"
        :upload="upload"
        :initial-urls="fileUrls"
        :accept="accept"
        :max-count="5"
        :max-size-mb="50"
        @error="onUploadError"
      />

      <a-form-item label="置顶">
        <a-switch v-model:checked="topChecked" />
      </a-form-item>
    </a-form>

    <div class="drawer-footer">
      <a-button @click="visible = false">取消</a-button>
      <a-button :loading="loading" @click="save">{{ isPublicView ? '保存并发布' : '保存草稿' }}</a-button>
      <a-button v-if="!isPublicView && store.can('wiki:article:submit')" type="primary" :loading="loading" @click="saveAndSubmit">
        {{ approvalSwitch.enabled.value ? '保存并提交审批' : '保存并发布' }}
      </a-button>
    </div>
  </a-drawer>

  <OrgPickerModal
    v-model:open="orgPickerOpen"
    :multiple="form.visibility === 'SPECIFIED'"
    :value="form.visibility === 'ORG' ? form.orgCode : form.specifiedOrgs"
    @confirm="onOrgConfirm"
  />
</template>

<style scoped>
.pointer-input { cursor: pointer; }
.drawer-footer { display: flex; justify-content: flex-end; gap: 8px; padding-top: 12px; }
</style>
