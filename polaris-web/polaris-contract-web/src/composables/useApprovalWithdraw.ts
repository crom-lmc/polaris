import { ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { useUserStore } from '@/stores/user'
import { withdrawApproval } from '@/api/approvals'

interface ApprovalInfoLike {
  id: string
  status?: number
  applicantName?: string
}

/**
 * 列表行撤回审批：先按业务单 ID 反查实例，再校验「进行中 + 发起人」，确认后撤回。
 * 雪花 ID 由反查接口 String 化保证精度；真正的身份校验在账号中心/审批中心按 Long 精确执行，
 * 前端放宽至多多显示按钮，不会误撤回。
 */
export function useApprovalWithdraw(
  fetchInfo: (id: string) => Promise<ApprovalInfoLike | null>,
  onDone: () => void
) {
  const store = useUserStore()
  const withdrawing = ref<string | null>(null)

  async function withdraw(row: { id: string; status?: string | number }) {
    if (withdrawing.value) return
    let info: ApprovalInfoLike | null
    try {
      info = await fetchInfo(String(row.id))
    } catch (e: any) {
      message.error(e?.message || '审批信息加载失败')
      return
    }
    if (!info?.id) { message.warning('该单据尚未发起审批'); return }
    if (info.status !== undefined && info.status !== 0) { message.warning('该审批已结束，无法撤回'); return }
    const me = store.me
    const name = me?.username || me?.name || ''
    if (info.applicantName && name && info.applicantName !== name) {
      message.warning('只有发起人可以撤回')
      return
    }
    Modal.confirm({
      title: '撤回这张审批单？',
      content: '撤回后流程立即结束，单据回到可编辑状态，可以修改后重新提交。',
      okText: '撤回', okType: 'danger', centered: true,
      onOk: async () => {
        withdrawing.value = String(row.id)
        try {
          await withdrawApproval(info!.id)
          message.success('已撤回')
          onDone()
        } catch (e: any) {
          message.error(e?.message || '撤回失败')
        } finally {
          withdrawing.value = null
        }
      }
    })
  }

  return { withdraw, withdrawing }
}
