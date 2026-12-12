import type { Directive } from 'vue'

/**
 * 顶部横向滚动条指令。
 *
 * 用法：给承载横向滚动的容器加 `v-top-scrollbar`。
 * 指令会在容器上方插入一个代理滚动条，隐藏容器原生的底部横向滚动条，
 * 并双向同步 scrollLeft，让用户在看到第一行数据时就能横向滚动。
 */

type TopScrollState = {
  proxy: HTMLDivElement
  inner: HTMLDivElement
  lock: boolean
  onTargetScroll: () => void
  onProxyScroll: () => void
  onWindowResize: () => void
  resizeObserver?: ResizeObserver
}

const states = new WeakMap<HTMLElement, TopScrollState>()

function sync(el: HTMLElement) {
  const state = states.get(el)
  if (!state) return
  const { proxy, inner } = state
  const overflow = el.scrollWidth - el.clientWidth
  if (overflow <= 1) {
    proxy.style.display = 'none'
    return
  }
  proxy.style.display = 'block'
  const width = `${el.scrollWidth}px`
  if (inner.style.width !== width) inner.style.width = width
  if (Math.abs(proxy.scrollLeft - el.scrollLeft) > 1) {
    proxy.scrollLeft = el.scrollLeft
  }
}

function mount(el: HTMLElement) {
  if (states.has(el)) return
  const parent = el.parentNode
  if (!parent) return

  const proxy = document.createElement('div')
  proxy.className = 'ft-hscrollbar'
  proxy.setAttribute('aria-hidden', 'true')
  const inner = document.createElement('div')
  inner.className = 'ft-hscrollbar-inner'
  proxy.appendChild(inner)
  parent.insertBefore(proxy, el)
  el.classList.add('ft-hscroll-target')

  const state: TopScrollState = {
    proxy,
    inner,
    lock: false,
    onTargetScroll: () => {
      if (state.lock) return
      state.lock = true
      proxy.scrollLeft = el.scrollLeft
      requestAnimationFrame(() => { state.lock = false })
    },
    onProxyScroll: () => {
      if (state.lock) return
      state.lock = true
      el.scrollLeft = proxy.scrollLeft
      requestAnimationFrame(() => { state.lock = false })
    },
    onWindowResize: () => sync(el)
  }
  states.set(el, state)

  el.addEventListener('scroll', state.onTargetScroll, { passive: true })
  proxy.addEventListener('scroll', state.onProxyScroll, { passive: true })
  window.addEventListener('resize', state.onWindowResize, { passive: true })

  if (typeof ResizeObserver !== 'undefined') {
    state.resizeObserver = new ResizeObserver(() => sync(el))
    state.resizeObserver.observe(el)
    const first = el.firstElementChild
    if (first) state.resizeObserver.observe(first)
  }

  requestAnimationFrame(() => sync(el))
}

function unmount(el: HTMLElement) {
  const state = states.get(el)
  if (!state) return
  el.removeEventListener('scroll', state.onTargetScroll)
  state.proxy.removeEventListener('scroll', state.onProxyScroll)
  window.removeEventListener('resize', state.onWindowResize)
  state.resizeObserver?.disconnect()
  state.proxy.parentNode?.removeChild(state.proxy)
  el.classList.remove('ft-hscroll-target')
  states.delete(el)
}

export const topScrollbar: Directive<HTMLElement> = {
  mounted(el) {
    mount(el)
  },
  updated(el) {
    sync(el)
  },
  unmounted(el) {
    unmount(el)
  }
}

export default topScrollbar
