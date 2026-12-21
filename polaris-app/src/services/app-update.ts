/**
 * App 版本检测与安装（单版本 + 开屏强制更新）。
 *
 * - 服务端永远只有一个版本，未配置 / 已是最新 / 检测失败一律放行；
 * - 下载链接每次现签，点更新时才取链接，避免签名过期；
 * - 安装统一走系统浏览器下载 APK，绕开国产 ROM（MIUI/HyperOS）对应用内静默安装的
 *   FileProvider 跨进程授权拦截（「解析软件包时出现问题(11)」/ not exported）；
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

/**
 * 用系统浏览器打开下载链接完成安装，彻底绕开 MIUI/HyperOS 对应用内静默安装的拦截。
 * 浏览器下载 APK 后需用户在系统弹窗确认安装，并给浏览器授予「安装未知应用」权限（一次授权即可）。
 * 下载链接每次现签、有时效，故在点击瞬间取 info.downloadUrl，不缓存。
 */
export function openDownloadInBrowser(info: AppUpdateInfo): void {
  // #ifndef APP-PLUS
  uni.showToast({ title: '请在浏览器中打开下载链接安装', icon: 'none' })
  // #endif
  // #ifdef APP-PLUS
  const url = info.downloadUrl || ''
  if (!url) {
    uni.showToast({ title: '下载地址已失效，请重新检测', icon: 'none' })
    return
  }
  // 小米/HyperOS 默认 openURL 常打不开下载链接（「下载地址不可用/创建任务失败」），
  // 指定浏览器包名逐个尝试：com.android.browser（国内系统默认，已实测可拉起）→
  // 夸克 → 国际版 → Chrome → 最后不带包名放开。errorCB 触发才试下一个，成功则不打断。
  const candidates = [
    'com.android.browser',
    'com.quark.browser',
    'com.mi.globalbrowser',
    'com.android.chrome',
    '',
  ]
  const tryOpen = (index: number) => {
    if (index >= candidates.length) {
      uni.showToast({ title: '无法打开浏览器，请手动复制下载链接安装', icon: 'none' })
      return
    }
    const identity = candidates[index]
    try {
      plus.runtime.openURL(
        url,
        () => tryOpen(index + 1),
        identity || undefined,
      )
    } catch {
      tryOpen(index + 1)
    }
  }
  tryOpen(0)
  // #endif
}

/** 安装包大小展示（开屏弹窗）。 */
export function formatApkSize(bytes?: number): string {
  if (!bytes || bytes <= 0) return ''
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}
