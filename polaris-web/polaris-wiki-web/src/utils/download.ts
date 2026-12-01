/** 浏览器下载工具：签名直链与 base64 字节统一走这里，避免各页面重复造轮子。 */

export function triggerDownload(fileName: string, url: string) {
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  a.remove()
}

/** base64 还原为 PDF Blob 下载；URL 用完立即释放，避免内存泄漏。 */
export function downloadBase64(fileName: string, base64: string, mime = 'application/pdf') {
  const binary = atob(base64 || '')
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
  const blobUrl = URL.createObjectURL(new Blob([bytes], { type: mime }))
  triggerDownload(fileName, blobUrl)
  window.setTimeout(() => URL.revokeObjectURL(blobUrl), 1000)
}
