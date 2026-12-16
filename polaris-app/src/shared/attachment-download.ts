/**
 * 附件下载共用逻辑：H5 直接打开服务端签名链接；App 下载后优先预览，不能预览则另存。
 * 审批详情与业务记录详情共用，避免两处行为不一致。
 */
export function downloadAttachment(url?: string | null, name = '附件'): void {
  if (!url) {
    uni.showToast({ title: '附件签名链接不可用，请稍后重试', icon: 'none' })
    return
  }
  // #ifdef H5
  const w = (globalThis as any).window
  if (w?.open) {
    w.open(url, '_blank')
    return
  }
  // #endif
  uni.showLoading({ title: '下载中' })
  uni.downloadFile({
    url,
    success: (res) => {
      uni.hideLoading()
      if (res.statusCode !== 200) {
        uni.showToast({ title: `附件下载失败（${res.statusCode}）`, icon: 'none' })
        return
      }
      openAttachmentFile(res.tempFilePath, name)
    },
    fail: () => {
      uni.hideLoading()
      uni.showToast({ title: '附件下载失败', icon: 'none' })
    },
  })
}

function openAttachmentFile(filePath: string, name: string) {
  const ext = (name.split('.').pop() || '').toLowerCase()
  const openable = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
  if (openable.includes(ext)) {
    uni.openDocument({
      filePath,
      fileType: ext as any,
      showMenu: true,
      fail: () => saveAttachment(filePath),
    })
    return
  }
  saveAttachment(filePath)
}

function saveAttachment(filePath: string) {
  uni.saveFile({
    tempFilePath: filePath,
    success: (res) => uni.showToast({ title: `已保存：${res.savedFilePath}`, icon: 'none' }),
    fail: () => uni.showToast({ title: '附件保存失败', icon: 'none' }),
  })
}
