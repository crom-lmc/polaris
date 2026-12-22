/**
 * 运行时动态开关当前页面的原生下拉刷新。
 * uni-app 的 enablePullDownRefresh 是页面级静态能力，无法按页签关闭；
 * App-PLUS 端改用官方推荐的 webview.setStyle({ pullToRefresh: { support } }) 动态切换，
 * 不会覆盖 uni-app 注册的 onPullDownRefresh 回调。
 * H5 端无此原生 API，由页面 onPullDownRefresh 内的状态判断短路兜底。
 */
export function setPullToRefreshEnabled(enabled: boolean): void {
  // #ifdef APP-PLUS
  try {
    const pages = getCurrentPages()
    const page = pages[pages.length - 1] as unknown as {
      $getAppWebview?: () => { setStyle?: (style: Record<string, unknown>) => void }
    }
    const wv = page?.$getAppWebview?.()
    const osName = (plus as unknown as { os?: { name?: string } }).os?.name
    wv?.setStyle?.({
      pullToRefresh: {
        support: enabled,
        style: osName === 'Android' ? 'circle' : 'default',
      },
    })
  } catch { /* 非 App 环境或 webview 未就绪时忽略 */ }
  // #endif
}
