import { describe, it, expect, vi } from 'vitest'
import { nextTick } from 'vue'

/** 极简 uni 桩：存储 + 原生 UI + 系统主题读取/监听 */
function installUniStub(initial?: string, sysTheme = 'light') {
  const store = new Map<string, string>()
  if (initial) store.set('polaris.theme.mode', initial)
  const nav = vi.fn()
  const tab = vi.fn()
  const bg = vi.fn()
  let themeCb: ((res: { theme?: string }) => void) | null = null
  let currentSysTheme = sysTheme
  const stub = {
    getStorageSync: (k: string) => store.get(k) ?? '',
    setStorageSync: (k: string, v: string) => { store.set(k, v) },
    setNavigationBarColor: nav,
    setTabBarStyle: tab,
    setBackgroundColor: bg,
    getSystemInfoSync: () => ({ theme: currentSysTheme }),
    onThemeChange: (cb: (res: { theme?: string }) => void) => { themeCb = cb },
    emitSystemTheme: (t: string) => { currentSysTheme = t; themeCb?.({ theme: t }) },
    __nav: nav,
    __tab: tab,
    __bg: bg,
    __store: store,
  }
  vi.stubGlobal('uni', stub)
  return stub
}

/** 每个用例重新加载模块，隔离模块级 ref 与系统主题监听状态 */
async function freshTheme(initial?: string, sysTheme = 'light') {
  vi.resetModules()
  const stub = installUniStub(initial, sysTheme)
  const mod = await import('@/services/theme')
  return { stub, ...mod }
}

describe('主题服务：浅色 / 深色 / 跟随系统', () => {
  it('setTheme dark 同步状态、class、原生区域并持久化', async () => {
    const { stub, setTheme, isDark, themeClass, themeMode } = await freshTheme()
    setTheme('dark')
    expect(themeMode.value).toBe('dark')
    expect(isDark.value).toBe(true)
    expect(themeClass.value).toBe('theme-dark')
    expect(stub.__store.get('polaris.theme.mode')).toBe('dark')
    expect(stub.__nav).toHaveBeenCalledWith(expect.objectContaining({ frontColor: '#ffffff' }))
    expect(stub.__tab).toHaveBeenCalledWith(expect.objectContaining({ borderStyle: 'white' }))
    expect(stub.__bg).toHaveBeenCalledWith(expect.objectContaining({ backgroundColor: '#0e1015' }))
  })

  it('切回 light 恢复浅色原生样式并持久化', async () => {
    const { stub, setTheme, isDark, themeClass } = await freshTheme()
    setTheme('dark')
    setTheme('light')
    expect(isDark.value).toBe(false)
    expect(themeClass.value).toBe('')
    expect(stub.__store.get('polaris.theme.mode')).toBe('light')
    expect(stub.__nav).toHaveBeenCalledWith(expect.objectContaining({ frontColor: '#000000' }))
    expect(stub.__tab).toHaveBeenCalledWith(expect.objectContaining({ borderStyle: 'black' }))
  })

  it('toggleTheme 在明暗之间切换', async () => {
    const { setTheme, toggleTheme, isDark } = await freshTheme()
    setTheme('light')
    expect(isDark.value).toBe(false)
    toggleTheme()
    expect(isDark.value).toBe(true)
    toggleTheme()
    expect(isDark.value).toBe(false)
  })

  it('跟随系统：读取系统深色，并在系统切浅时联动', async () => {
    const { stub, initTheme, setTheme, isDark, themeClass, themeMode } =
      await freshTheme(undefined, 'dark')
    initTheme()
    setTheme('system')
    expect(themeMode.value).toBe('system')
    expect(isDark.value).toBe(true)
    expect(themeClass.value).toBe('theme-dark')
    expect(stub.__store.get('polaris.theme.mode')).toBe('system')

    stub.emitSystemTheme('light')
    await nextTick()
    expect(isDark.value).toBe(false)
    expect(themeClass.value).toBe('')
  })

  it('initTheme 应用已保存主题并同步原生区域', async () => {
    const { stub, initTheme, isDark } = await freshTheme('dark')
    initTheme()
    expect(isDark.value).toBe(true)
    expect(stub.__nav).toHaveBeenCalled()
    expect(stub.__tab).toHaveBeenCalled()
    expect(stub.__bg).toHaveBeenCalledWith(expect.objectContaining({ backgroundColor: '#0e1015' }))
  })

  it('applyPageChrome 页面切换后重新应用导航栏、tabBar 与窗口背景', async () => {
    const { stub, setTheme, applyPageChrome } = await freshTheme()
    setTheme('dark')
    stub.__nav.mockClear()
    stub.__tab.mockClear()
    stub.__bg.mockClear()
    applyPageChrome()
    expect(stub.__nav).toHaveBeenCalledWith(expect.objectContaining({
      backgroundColor: '#151821', frontColor: '#ffffff',
      animation: { duration: 0, timingFunc: 'linear' },
    }))
    expect(stub.__tab).toHaveBeenCalledWith(expect.objectContaining({
      backgroundColor: '#151821', borderStyle: 'white',
    }))
    expect(stub.__bg).toHaveBeenCalledWith(expect.objectContaining({ backgroundColor: '#0e1015' }))
  })

  it('setNavigationBarColor 显式关闭渐变动画（消除白→深色过渡过程）', async () => {
    const { stub, setTheme } = await freshTheme()
    setTheme('dark')
    const call = stub.__nav.mock.calls[0][0] as { animation?: { duration: number } }
    expect(call.animation).toEqual({ duration: 0, timingFunc: 'linear' })
  })
})
