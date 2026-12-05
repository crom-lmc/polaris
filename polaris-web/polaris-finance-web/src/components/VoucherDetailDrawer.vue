<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  fetchPublicDict, getVoucher, listVouchers, subjectOptions,
  type DictOption, type SubjectVO, type VoucherVO
} from '@/api/finance'
import AttachmentLinks from '@shared/components/AttachmentLinks.vue'
import { fmtDate, sourceLabel, statusColor, statusLabel, subjectName, yuan } from '@/utils/format'

/**
 * 凭证详情只读抽屉：财务各列表统一复用。
 * 支持按凭证号（业务单据关联凭证）或凭证 ID（凭证列表追溯）打开。
 */
const props = withDefaults(defineProps<{
  open: boolean
  voucherNo?: string
  voucherId?: string
  width?: number
}>(), { width: 560 })
const emit = defineEmits<{ (e: 'update:open', value: boolean): void }>()
const visible = computed({
  get: () => props.open,
  set: (v: boolean) => emit('update:open', v)
})
const route = useRoute()
const router = useRouter()
/** 上下游跳转：单据 → 凭证已由各业务列表承担；这里补凭证 → 来源单据、凭证 → 凭证管理 */
const sourcePath = (type?: string) => type === 'EXPENSE' ? '/expense' : (type === 'AR' || type === 'AP') ? '/ar-ap' : ''
const showVoucherLink = computed(() => route.path !== '/voucher')
function goSource() {
  const path = sourcePath(voucher.value?.sourceType)
  if (!path || !voucher.value?.sourceNo) return
  visible.value = false
  void router.push({ path, query: { keyword: voucher.value.sourceNo } })
}
function goVoucher() {
  if (!voucher.value) return
  visible.value = false
  void router.push({ path: '/voucher', query: { keyword: voucher.value.no } })
}

const loading = ref(false)
const voucher = ref<VoucherVO | null>(null)
const voucherTypes = ref<{ label: string; value: string }[]>([])
const subjects = ref<SubjectVO[]>([])
const voucherTypeLabel = (v?: string) => voucherTypes.value.find((o) => o.value === v)?.label || v || '记账凭证'
const subjectLabel = (v?: string) => subjectName(v, subjects.value)
const attachments = computed(() => (voucher.value?.fileIds || []).map((fileId, i) => ({
  fileId,
  name: `附件 ${i + 1}`,
  url: voucher.value?.attachmentUrls?.[i] || null
})))

async function load() {
  voucher.value = null
  if (!props.voucherId && !props.voucherNo) return
  loading.value = true
  try {
    let id = props.voucherId
    if (!id) {
      // 凭证号是业务外键；列表接口 keyword 已下推后端按凭证号精确/模糊过滤
      const res = await listVouchers({ keyword: props.voucherNo, page: 1, size: 20 })
      const hit = (res.list || []).find((v) => v.no === props.voucherNo) || res.list?.[0]
      if (!hit) {
        message.warning(`未找到凭证 ${props.voucherNo}`)
        return
      }
      id = hit.id
    }
    voucher.value = await getVoucher(id)
  } catch (e: any) {
    message.error(e?.message || '加载凭证详情失败')
  } finally {
    loading.value = false
  }
}

watch(() => props.open, (open) => { if (open) void load() })
watch(() => [props.voucherId, props.voucherNo], () => { if (props.open) void load() })
onMounted(async () => {
  try {
    const dicts: DictOption[] = await fetchPublicDict('finance.voucher_type') || []
    voucherTypes.value = dicts.map((d) => ({ label: d.label, value: d.value }))
  } catch { /* 字典可空，展示原始编码 */ }
  try { subjects.value = await subjectOptions() || [] } catch { /* 科目可空，展示原值 */ }
})
</script>

<template>
  <a-drawer v-model:open="visible" title="凭证信息" :width="width" placement="right">
    <a-spin :spinning="loading">
      <a-descriptions v-if="voucher" :column="1" bordered size="small">
        <a-descriptions-item label="凭证号">{{ voucher.no }}</a-descriptions-item>
        <a-descriptions-item label="凭证类型">{{ voucherTypeLabel(voucher.voucherType) }}</a-descriptions-item>
        <a-descriptions-item label="来源类型">{{ sourceLabel(voucher.sourceType) }}</a-descriptions-item>
        <a-descriptions-item label="来源单据">
          <a v-if="voucher.sourceNo && sourcePath(voucher.sourceType)" @click="goSource" :title="`查看来源单据 ${voucher.sourceNo}`">{{ voucher.sourceNo }}</a>
          <span v-else>{{ voucher.sourceNo || '-' }}</span>
        </a-descriptions-item>
        <a-descriptions-item label="摘要">{{ voucher.summary || '-' }}</a-descriptions-item>
        <a-descriptions-item label="会计科目">{{ subjectLabel(voucher.subject) }}</a-descriptions-item>
        <a-descriptions-item label="金额">{{ yuan(voucher.amount) }}</a-descriptions-item>
        <a-descriptions-item label="状态">
          <a-tag :color="statusColor(voucher.status)">{{ statusLabel(voucher.status) }}</a-tag>
        </a-descriptions-item>
        <a-descriptions-item label="关联合同">{{ voucher.contractNo || '-' }}</a-descriptions-item>
        <a-descriptions-item label="归属部门">{{ voucher.dept || '-' }}</a-descriptions-item>
        <a-descriptions-item label="制单人">{{ voucher.creator || '-' }}</a-descriptions-item>
        <a-descriptions-item label="审核人 / 过账人">{{ voucher.reviewer || '-' }} / {{ voucher.poster || '-' }}</a-descriptions-item>
        <a-descriptions-item label="日期">{{ fmtDate(voucher.date) }}</a-descriptions-item>
        <a-descriptions-item label="凭证附件">
          <AttachmentLinks :links="attachments" fallback="无附件" />
        </a-descriptions-item>
      </a-descriptions>
    </a-spin>
    <template #footer>
      <div class="drawer-footer">
        <a-button v-if="showVoucherLink && voucher" @click="goVoucher">在凭证管理中查看</a-button>
        <a-button type="primary" @click="visible = false">关闭</a-button>
      </div>
    </template>
  </a-drawer>
</template>
