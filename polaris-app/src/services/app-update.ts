/**
 * App 版本检测与 APK 安装（单版本 + 开屏强制更新）。
 *
 * - 服务端永远只有一个版本，未配置 / 已是最新 / 检测失败一律放行；
 * - 下载链接每次现签，点更新时才下载，避免签名过期；
 * - H5 端不做检测与安装，空实现直接放行。
 */
import { apiRequest } from '@/core/network/api-client'
import { APP_CODE } from './business-api'

export interface AppUpdateInfo {
  hasUpdate: boolean
  force?: boolean
  versionName?: string
  versionCode?: number
  changeLog?: string
  apkSize?: number
  sha256?: string
  downloadUrl?: string
}

/** 「关于 - 版本说明」单条发布记录（后端已按发布时间倒叙）。 */
export interface AppReleaseNote {
  versionName: string
  versionCode: number
  changeLog: string
  publishedAt: string
}

/** 读取后台已发布版本说明，失败返回 null 让页面回退静态内容。 */
export async function fetchReleaseNotes(): Promise<AppReleaseNote[] | null> {
  // #ifndef APP-PLUS
  return null
  // #endif
  // #ifdef APP-PLUS
  try {
    const data = await apiRequest<AppReleaseNote[]>({
      appCode: APP_CODE.settings,
      url: '/api/settings/app/version/releases',
      method: 'GET',
      offline: false,
    })
    return Array.isArray(data) ? data : null
  } catch {
    return null
  }
  // #endif
}

/** 运行时版本：优先取 manifest 的 versionName，避免改包忘改 env 变量。 */
export function currentAppVersion(): string {
  // #ifdef APP-PLUS
  try {
    const v = uni.getAppBaseInfo?.().appVersion || plus.runtime.version || ''
    if (v) return v
  } catch {
    /* 忽略：回退编译期版本 */
  }
  // #endif
  return (import.meta.env.VITE_APP_VERSION || '1.0.0').trim()
}

/** 开屏 / 关于页共用：失败返回 null，让调用方走正常放行分支。 */
export async function checkAppUpdate(): Promise<AppUpdateInfo | null> {
  // #ifndef APP-PLUS
  return null
  // #endif
  // #ifdef APP-PLUS
  try {
    const version = encodeURIComponent(currentAppVersion())
    const data = await apiRequest<AppUpdateInfo>({
      appCode: APP_CODE.settings,
      url: `/api/settings/app/version/latest?current=${version}`,
      method: 'GET',
      offline: false,
    })
    if (!data || !data.hasUpdate || !data.downloadUrl) return null
    return data
  } catch {
    return null
  }
  // #endif
}

/** 下载 → 摘要校验 → 安装 → 重启；失败向上抛，由页面提示重试。 */
export async function downloadAndInstall(
  info: AppUpdateInfo,
  onProgress?: (percent: number) => void,
): Promise<void> {
  // #ifndef APP-PLUS
  throw new Error('当前平台不支持安装 APK')
  // #endif
  // #ifdef APP-PLUS
  // 条件编译在 TS 视角下前面的 throw 是「不可达后续」分支，这里显式兜底避免类型推断失真
  const url = info.downloadUrl || ''
  if (!url) throw new Error('下载地址已失效，请重新检测')
  const file = await downloadApk(url, onProgress)
  const expected = info.sha256 || ''
  if (expected) {
    const matched = await verifySha256(file, expected)
    if (matched === false) throw new Error('安装包校验失败，请重试')
  }
  // MIUI 等 ROM 会在系统安装器里拦截静默安装，此时 plus.runtime.install 的 success/error
  // 都不回调，Promise 永久挂起、界面卡在「正在下载…」。用超时兜底，超时后让调用方
  // 显示错误并提供「重试/退出」，避免强制更新陷入死循环。
  const INSTALL_TIMEOUT_MS = 60_000
  await new Promise<void>((resolve, reject) => {
    let settled = false
    const timer = setTimeout(() => {
      if (settled) return
      settled = true
      reject(new Error('安装未完成，请在系统弹窗中确认；若被拦截，请退出后重试'))
    }, INSTALL_TIMEOUT_MS)
    plus.runtime.install(
      file,
      { force: false },
      () => {
        if (settled) return
        settled = true
        clearTimeout(timer)
        plus.runtime.restart()
        resolve()
      },
      (error: unknown) => {
        if (settled) return
        settled = true
        clearTimeout(timer)
        reject(new Error(describe(error, '安装失败')))
      },
    )
  })
  // #endif
}

// #ifdef APP-PLUS
function downloadApk(url: string, onProgress?: (percent: number) => void): Promise<string> {
  return new Promise((resolve, reject) => {
    const task = uni.downloadFile({
      url,
      success: (res) => {
        if (res.statusCode === 200 && res.tempFilePath) {
          // install 靠扩展名区分 APK 与 WGT：uni.downloadFile 的临时文件无后缀，
          // 直接安装会被误判成 wgt 报 -1201「WGT/WGTU文件格式错误」，先落到 .apk 路径。
          normalizeApkFile(res.tempFilePath).then(resolve, reject)
        } else {
          reject(new Error(`下载失败（HTTP ${res.statusCode}）`))
        }
      },
      fail: (error) => reject(new Error(error.errMsg || '下载失败')),
    })
    task.onProgressUpdate?.((res) => onProgress?.(res.progress))
  })
}

/** 下载临时文件复制到应用私有目录下带 .apk 后缀的文件，返回可被 install 识别的本地路径。 */
function normalizeApkFile(tempPath: string): Promise<string> {
  return new Promise((resolve, reject) => {
    // #ifdef APP-PLUS
    const targetName = `polaris-update-${Date.now()}.apk`
    plus.io.resolveLocalFileSystemURL(tempPath, (entry) => {
      plus.io.resolveLocalFileSystemURL('_doc/', (dir) => {
        (entry as unknown as PlusIoFileEntry).copyTo(
          dir,
          targetName,
          (copied) => resolve((copied as unknown as PlusIoFileEntry).fullPath || targetName),
          () => reject(new Error('安装包保存失败，请重试')),
        )
      }, () => reject(new Error('安装包目录不可用')))
    }, () => reject(new Error('安装包不存在')))
    // #endif
  })
}

/**
 * 返回 true/false 表示校验结果；null 表示当前环境无法读取字节或不支持 WebCrypto，
 * 此时跳过校验，避免环境能力缺失把用户卡在强制更新弹窗。
 */
async function verifySha256(path: string, expected: string): Promise<boolean | null> {
  try {
    const dataUrl = await new Promise<string>((resolve, reject) => {
      plus.io.resolveLocalFileSystemURL(
        path,
        (entry) => {
          // HTML5+ 类型定义把回调写成目录项，运行时按路径返回文件项
          const fileEntry = entry as unknown as PlusIoFileEntry
          fileEntry.file(
            (file) => {
              const reader = new plus.io.FileReader()
              reader.onloadend = (event) => {
                const target = event.target as unknown as { result?: string }
                resolve(String(target?.result || ''))
              }
              reader.onerror = () => reject(new Error('读取安装包失败'))
              reader.readAsDataURL(file)
            },
            () => reject(new Error('读取安装包失败')),
          )
        },
        () => reject(new Error('安装包不存在')),
      )
    })
    const subtle = globalThis.crypto?.subtle
    if (!subtle || !dataUrl.includes(',')) return null
    const binary = atob(dataUrl.slice(dataUrl.indexOf(',') + 1))
    const bytes = new Uint8Array(binary.length)
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
    const digest = await subtle.digest('SHA-256', bytes)
    const hex = Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, '0')).join('')
    return hex.toLowerCase() === expected.toLowerCase()
  } catch {
    return null
  }
}
// #endif

function describe(error: unknown, fallback: string): string {
  if (!error) return fallback
  if (typeof error === 'string') return error
  const obj = error as { errMsg?: string; message?: string }
  return obj.errMsg || obj.message || fallback
}

/** 安装包大小展示（开屏弹窗）。 */
export function formatApkSize(bytes?: number): string {
  if (!bytes || bytes <= 0) return ''
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}
