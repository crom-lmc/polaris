/**
 * 证书锁定（SSL Pinning）能力边界说明：
 * - H5：由浏览器信任链负责，无法也不应做 SPKI 锁定。
 * - App（uni-app）：uni.request 不暴露证书校验回调，标准做法是用原生插件
 *   （如 DCloud 插件市场的 SSL/证书校验插件，或自定义 UTS/Android/iOS 原生层）拦截校验证书公钥。
 *   本期只做配置解析与开关占位：config.certPins 提供 host->SPKI Base64 映射，
 *   待引入原生插件时把 verify() 接入插件回调即可，不阻塞当前开发。
 *
 * 指纹生成（与 Flutter 版一致，基于证书 SubjectPublicKeyInfo）：
 *   openssl s_client -connect host:443 -servername host </dev/null 2>/dev/null \
 *     | openssl x509 -pubkey -noout | openssl pkey -pubin -outform DER \
 *     | openssl dgst -sha256 -binary | openssl base64 -A
 */
import { config } from '@/config'

/** 某 host 是否配置了锁定指纹 */
export function isPinned(host: string): boolean {
  return (config.certPins[host.toLowerCase()] || []).length > 0
}

/** 期望的 SPKI 指纹列表 */
export function expectedPins(host: string): string[] {
  return config.certPins[host.toLowerCase()] || []
}

/**
 * 接入点：原生插件拿到实际证书 SPKI 指纹后调用本方法比对。
 * 返回 true 表示允许连接。未配置该 host 时返回 true（走系统信任链）。
 */
export function verifyPin(host: string, actualSpkiBase64: string): boolean {
  const pins = expectedPins(host)
  if (!pins.length) return true
  return pins.includes(actualSpkiBase64)
}
