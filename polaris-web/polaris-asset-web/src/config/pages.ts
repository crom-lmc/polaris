export interface FieldDef {
  key: string
  label: string
  type?: 'input' | 'textarea' | 'number' | 'select' | 'date' | 'month' | 'person' | 'org' | 'asset' | 'consumable'
  options?: Array<{ value: string; label: string }>
  required?: boolean
  placeholder?: string
  /** person 类型：选中人员后把其所属组织名称写入该字段（组织只读、不可修改） */
  linkOrg?: string
  /** 只读展示：如由人员联动带出的组织字段 */
  readonly?: boolean
  /** asset 类型允许的资产状态（后端编码），默认仅 IDLE；调拨等场景传 IN_USE */
  assetStatuses?: string[]
}

export interface RowAction {
  label: string
  path: string
  perm: string
  method?: 'post' | 'delete'
  visibleStatuses?: string[]
  danger?: boolean
  detail?: boolean
}

export interface PageConfig {
  key: string
  path: string
  title: string
  appCode: string
  searchPlaceholder: string
  columns: Array<{ title: string; dataIndex: string; width?: number; ellipsis?: boolean; labels?: Record<string, string> }>
  fields: FieldDef[]
  statusOptions?: Array<{ value: string; label: string }>
  rowActions?: RowAction[]
  editableStatuses?: string[]
  createPerm?: string
  editPerm?: string
  /** 列表刷新按钮权限码；不配则不显示刷新按钮 */
  refreshPerm?: string
  minWidth: number
  hideTable?: boolean
  defaultForm?: Record<string, unknown>
}
