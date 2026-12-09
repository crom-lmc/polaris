import type { Component } from 'vue'

/** 后端下发的菜单元信息（字段与 sso-common MenuMeta 一致） */
export interface MenuMetaLike {
  code: string
  name: string
  sort: number
  parentCode?: string | null
}

/** 前端菜单映射：权限码 → 路由 + 图标 */
export interface MenuRoute {
  /** vue-router 的 path（以 / 开头） */
  path: string
  /** 菜单图标组件（由各应用注入，共享目录不直接依赖 icons 包） */
  icon?: Component
  /** 移动端底部 tab 的短标题（可选） */
  short?: string
  /** 移动端底部 tab 的展示标题（可选，优先于 short） */
  tabLabel?: string
}
