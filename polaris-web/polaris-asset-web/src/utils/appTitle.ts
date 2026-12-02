import { ref } from 'vue'
import { fetchMyApps } from '@/api/app'

const cache = new Map<string, string>()
const pending = new Map<string, Promise<string>>()

export const appName = ref('北极星仓·资产中心')

export function resolveAppName(appCode: string): Promise<string> {
  const cached = cache.get(appCode)
  if (cached) {
    appName.value = cached
    return Promise.resolve(cached)
  }
  let task = pending.get(appCode)
  if (!task) {
    task = fetchMyApps()
      .then((apps) => (apps || []).find((a) => a.code === appCode)?.name || '')
      .then((name) => {
        if (name) {
          cache.set(appCode, name)
          appName.value = name
        }
        return name
      })
      .catch(() => '')
      .finally(() => pending.delete(appCode))
    pending.set(appCode, task)
  }
  return task
}

export function renderAppTitle(pageTitle?: string) {
  const base = appName.value || '北极星仓·资产中心'
  document.title = pageTitle ? `${pageTitle} · ${base}` : base
}
