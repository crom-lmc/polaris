/**
 * 工单附件选择：图片走 chooseImage（全端可用），文档走 chooseFile(H5) / chooseMessageFile(微信)。
 * App-Plus 若无通用文件选择器，则提示用户改用图片附件，不静默失败。
 * 统一读成 base64 后再交给业务接口上传（业务服务不接二进制）。
 */
export interface PickedFile {
  name: string
  type: string
  base64: string
}

const MIME_BY_EXT: Record<string, string> = {
  pdf: 'application/pdf',
  doc: 'application/msword',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  xls: 'application/vnd.ms-excel',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  ppt: 'application/vnd.ms-powerpoint',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  txt: 'text/plain',
  zip: 'application/zip',
  rar: 'application/x-rar-compressed',
  png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', webp: 'image/webp',
}

function mimeOf(name: string, fallback = 'application/octet-stream'): string {
  const ext = String(name || '').split('.').pop()?.toLowerCase() || ''
  return MIME_BY_EXT[ext] || fallback
}

function baseName(path: string): string {
  return String(path || '').split('/').pop()?.split('\\').pop() || `attachment-${Date.now()}`
}

export function readFileBase64(path: string): Promise<string> {
  return new Promise((resolve, reject) => {
    // #ifdef H5
    fetch(path)
      .then((r) => r.blob())
      .then((blob) => {
        const reader = new FileReader()
        reader.onload = () => resolve(String(reader.result || '').split(',')[1] || '')
        reader.onerror = () => reject(new Error('读取文件失败'))
        reader.readAsDataURL(blob)
      })
      .catch(reject)
    // #endif
    // #ifndef H5
    uni.getFileSystemManager().readFile({
      filePath: path,
      encoding: 'base64',
      success: (r: any) => resolve(String(r.data || '')),
      fail: (err: any) => reject(new Error(err?.errMsg || '读取文件失败')),
    })
    // #endif
  })
}

function toPicked(path: string, name?: string, type?: string): Promise<PickedFile> {
  return readFileBase64(path).then((base64) => ({
    name: name || baseName(path),
    type: type || mimeOf(name || path, 'image/jpeg'),
    base64,
  }))
}

/** 图片：拍照或相册，全端可用 */
export function pickImages(count = 3): Promise<PickedFile[]> {
  return new Promise((resolve) => {
    uni.chooseImage({
      count,
      sizeType: ['original', 'compressed'],
      sourceType: ['album', 'camera'],
      success: async (res: any) => {
        const paths: string[] = res.tempFilePaths || []
        const files = await Promise.all(paths.map((p) => toPicked(p)))
        resolve(files)
      },
      fail: () => resolve([]),
    })
  })
}

/** App-Plus 没有 chooseFile，用 webview 原生 input 选择文档（真机可拉起系统文件选择）。 */
function pickDocumentsViaDom(count: number): Promise<PickedFile[]> {
  return new Promise((resolve) => {
    // #ifdef APP-PLUS
    const input = document.createElement('input')
    input.type = 'file'
    input.multiple = count > 1
    input.style.display = 'none'
    input.onchange = async () => {
      const rows = Array.from(input.files || []).slice(0, count)
      const files = await Promise.all(rows.map((f) => new Promise<PickedFile | null>((done) => {
        const reader = new FileReader()
        reader.onload = () => done({
          name: f.name,
          type: f.type || mimeOf(f.name),
          base64: String(reader.result || '').split(',')[1] || '',
        })
        reader.onerror = () => done(null)
        reader.readAsDataURL(f)
      })))
      input.remove()
      resolve(files.filter((f): f is PickedFile => !!f && !!f.base64))
    }
    document.body.appendChild(input)
    input.click()
    // #endif
  })
}

/** 文档：H5 用 chooseFile，微信小程序用 chooseMessageFile，App 用 webview input；其它端给出明确提示。 */
export function pickDocuments(count = 3): Promise<PickedFile[]> {
  return new Promise((resolve) => {
    const u = uni as any
    const done = async (rows: any[]) => {
      const files = await Promise.all(rows.map((f) =>
        toPicked(f.path || f.filePath || '', f.name || '', f.type || '')))
      resolve(files.filter((f) => !!f.base64))
    }
    // #ifdef H5
    if (typeof u.chooseFile === 'function') {
      u.chooseFile({ count, type: 'all', success: (res: any) => void done(res.tempFiles || []), fail: () => resolve([]) })
      return
    }
    // #endif
    // #ifdef MP-WEIXIN
    if (typeof u.chooseMessageFile === 'function') {
      u.chooseMessageFile({ count, type: 'file', success: (res: any) => void done(res.tempFiles || []), fail: () => resolve([]) })
      return
    }
    // #endif
    // #ifdef APP-PLUS
    void pickDocumentsViaDom(count).then(resolve)
    return
    // #endif
    uni.showToast({ title: '当前端暂不支持选择文档，请选择图片', icon: 'none' })
    resolve([])
  })
}
