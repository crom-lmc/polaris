/**
 * 路由记录的最小结构。
 * 刻意不 import vue-router：本文件位于 _shared，跨 17 个应用复用，
 * 而 vue-router 类型只装在各自应用的 node_modules 里，_shared 位置无法解析。
 */
type RouteLike = {
  path: string
  meta?: Record<string, any> | null
  children?: readonly RouteLike[] | null
}

/**
 * 从路由表按声明顺序取当前账号有权限访问的第一个菜单路径。
 *
 * 用途：应用入口（概览/工作台）在账号无该页权限时自动降级，避免单点进入应用直接甩 403。
 * 首个有权限菜单通常就是概览本身（概览排在路由表最前），此时返回概览，行为不变；
 * 无概览权限时顺延到下一个有权限菜单。用户主动点击其它无权限菜单仍由守卫走 403。
 *
 * - 跳过 public / hidden / 无 perm / 含动态参数（:id）的路由；
 * - 父子相对路径自动拼接成绝对路径；
 * - 全部无权限时返回 null，由调用方决定降级方式。
 */
export function firstAllowedRoutePath(
  routes: readonly RouteLike[],
  can: (perm: string) => boolean
): string | null {
  const walk = (list: readonly RouteLike[], base: string): string | null => {
    for (const route of list) {
      const raw = String(route.path ?? '')
      if (raw.includes(':')) continue
      const full = raw.startsWith('/') ? raw : `${base}/${raw}`.replace(/\/+/g, '/')
      const meta = route.meta ?? {}
      if (meta.perm && !meta.public && !meta.hidden && can(meta.perm)) {
        return full || '/'
      }
      if (route.children?.length) {
        const hit = walk(route.children, full)
        if (hit) return hit
      }
    }
    return null
  }
  return walk(routes, '')
}
