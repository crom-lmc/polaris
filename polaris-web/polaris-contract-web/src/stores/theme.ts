import { defineStore } from 'pinia'
import { computed, onScopeDispose, ref, watch } from 'vue'
import { theme as antdTheme } from 'ant-design-vue'

export type ThemeMode = 'light' | 'dark'

const STORAGE_KEY = 'contract_theme'
const THEME_COOKIE = 'polaris_theme'
const COOKIE_MAX_AGE = 60 * 60 * 24 * 365

function readCookieMode(): ThemeMode | null {
  try {
    const hit = document.cookie.split('; ').find((item) => item.startsWith(`${THEME_COOKIE}=`))
    const value = hit ? hit.slice(THEME_COOKIE.length + 1) : ''
    return value === 'light' || value === 'dark' ? value : null
  } catch {
    return null
  }
}

function writeCookieMode(mode: ThemeMode) {
  try {
    const host = window.location.hostname
    const isIpv4 = /^\d{1,3}(\.\d{1,3}){3}$/.test(host)
    const parts = host.split('.')
    const domain = !isIpv4 && parts.length >= 3 ? `; domain=.${parts.slice(-2).join('.')}` : ''
    document.cookie = `${THEME_COOKIE}=${mode}; path=/; max-age=${COOKIE_MAX_AGE}; SameSite=Lax${domain}`
  } catch { /* cookie 不可用时忽略，仍用 localStorage 兜底 */ }
}

function resolveInitial(): ThemeMode {
  const shared = readCookieMode()
  if (shared) return shared
  try {
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved === 'light' || saved === 'dark') return saved
    if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) return 'dark'
  } catch { /* 隐私模式下回退默认 */ }
  return 'light'
}

function applyDom(mode: ThemeMode) {
  document.documentElement.setAttribute('data-theme', mode)
  writeCookieMode(mode)
  try { localStorage.setItem(STORAGE_KEY, mode) } catch { /* 忽略写入失败 */ }
}

export const useThemeStore = defineStore('theme', () => {
  const mode = ref<ThemeMode>(resolveInitial())
  applyDom(mode.value)

  // 从其它应用切回本页时同步共享主题；作用域销毁时成对移除监听
  const onFocus = () => {
    const shared = readCookieMode()
    if (shared && shared !== mode.value) mode.value = shared
  }
  window.addEventListener('focus', onFocus)
  onScopeDispose(() => window.removeEventListener('focus', onFocus))

  const antTheme = computed(() => {
    const isDark = mode.value === 'dark'
    return {
      algorithm: isDark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
      token: {
        colorPrimary: '#2f54eb',
        borderRadius: 6,
        // 深色模式所有容器/浮层与页面底色统一，避免表格、卡片、抽屉出现深浅不一的块面
        colorBgLayout: isDark ? '#0f1115' : '#f5f6f8',
        colorBgContainer: isDark ? '#0f1115' : '#ffffff',
        colorBgElevated: isDark ? '#0f1115' : '#ffffff',
      },
      components: {
        Menu: {
          itemSelectedBg: isDark ? 'rgba(47, 84, 235, 0.20)' : '#e6ebff',
          itemSelectedColor: isDark ? 'rgba(255, 255, 255, 0.95)' : '#2f54eb',
          itemHoverBg: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.04)',
          itemColor: isDark ? 'rgba(255, 255, 255, 0.75)' : 'rgba(0, 0, 0, 0.88)'
        },
        Card: { colorBgContainer: isDark ? '#0f1115' : '#ffffff' },
        Tree: {
          nodeSelectedBg: 'transparent',
          nodeHoverBg: isDark ? 'rgba(255, 255, 255, 0.06)' : 'rgba(0, 0, 0, 0.04)'
        }
      }
    }
  })

  function setMode(m: ThemeMode) { mode.value = m }
  function toggle() { mode.value = mode.value === 'dark' ? 'light' : 'dark' }

  watch(mode, (m) => applyDom(m))

  return { mode, antTheme, setMode, toggle }
})
