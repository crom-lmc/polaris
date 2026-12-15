<template>
  <div class="page-container dict-page">
    <div class="page-root">
      <a-tabs v-model:active-key="activeTab" class="dict-tabs" size="small">
        <a-tab-pane key="split" :tab="store.permName('dict:view:dict-type-item', '字典类型 / 字典项')">
          <div class="dict-split">
        <!-- 左：字典类型 -->
        <section class="panel">
          <div class="panel-head">
            <span>字典类型</span>
            <a-space :size="8">
              <a-input
                v-model:value="typeKeyword"
                placeholder="搜编码 / 名称"
                allow-clear
                style="width: 150px"
                @press-enter="loadTypes"
              />
              <a-button v-if="store.can('dict:view:query')" @click="loadTypes">{{ store.permName('dict:view:query', '查询') }}</a-button>
              <a-button v-if="store.can('dict:type:manage')" type="primary" @click="openTypeModal()">{{ store.permName('dict:type:manage', '新建类型') }}</a-button>
            </a-space>
          </div>
          <div class="panel-body table-body type-body">
            <a-table
              :columns="typeColumns"
              :data-source="types"
              :loading="typeLoading"
              row-key="id"
              size="small"
              :pagination="false"
              :row-class-name="(r: DictType) => (selected?.id === r.id ? 'row-active' : '')"
              :custom-row="(r: DictType) => ({ onClick: () => selectType(r), class: 'type-row' })"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'code'">
                  <a-tooltip :title="record.code" placement="topLeft">
                    <span class="mono">{{ record.code }}</span>
                  </a-tooltip>
                </template>
                <template v-if="column.key === 'appCode'">
                  <span>{{ record.appCode || '全局' }}</span>
                </template>
                <template v-if="column.key === 'status'">
                  <a-tag :color="record.status === 1 ? 'green' : 'default'">
                    {{ record.status === 1 ? '启用' : '停用' }}
                  </a-tag>
                </template>
                <template v-if="column.key === 'action'">
                  <a-space :size="12">
                    <a v-if="store.can('dict:type:manage')" @click.stop="openTypeModal(record)">{{ store.permName('dict:item:manage:edit', '编辑') }}</a>
                    <a
                      v-if="store.can('dict:type:manage') && record.builtIn !== 1"
                      class="danger"
                      @click.stop="removeType(record)"
                    >{{ store.permName('dict:item:manage:delete', '删除') }}</a>
                    <a-tooltip v-else-if="record.builtIn === 1" title="内置类型不允许删除">
                      <span class="muted">内置</span>
                    </a-tooltip>
                  </a-space>
                </template>
              </template>
            </a-table>
          </div>
        </section>

        <!-- 右：字典项 -->
        <section class="panel">
          <div class="panel-head">
            <span>
              字典项
              <span v-if="selected" class="muted head-sub">
                · {{ selected.name }}（{{ selected.code }}）
              </span>
            </span>
            <a-space :size="8">
              <a-checkbox v-model:checked="includeDisabled" @change="loadItems">显示停用项</a-checkbox>
              <a-button
                v-if="selected && store.can('dict:item:manage')"
                type="primary"
                :disabled="!selected"
                @click="openItemModal()"
              >{{ store.permName('dict:item:manage', '新建字典项') }}</a-button>
            </a-space>
          </div>
          <div class="panel-body table-body">
            <a-empty
              v-if="!selected"
              description="在左侧选择一个字典类型，管理它下面的字典项"
              style="margin-top: 80px"
            />
            <a-table
              v-else
              :columns="itemColumns"
              :data-source="items"
              :loading="itemLoading"
              row-key="id"
              size="small"
              :pagination="false"
              :scroll="{ x: 610 }"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'value'">
                  <a-tooltip :title="record.value" placement="topLeft">
                    <span class="mono">{{ record.value }}</span>
                  </a-tooltip>
                </template>
                <template v-if="column.key === 'status'">
                  <a-tag :color="record.status === 1 ? 'green' : 'default'">
                    {{ record.status === 1 ? '启用' : '停用' }}
                  </a-tag>
                </template>
                <template v-if="column.key === 'remark'">
                  <a-tooltip v-if="record.remark" :title="record.remark">
                    <span class="remark-cell">{{ formatRemark(record.remark) }}</span>
                  </a-tooltip>
                  <span v-else>-</span>
                </template>
                <template v-if="column.key === 'action'">
                  <a-space :size="12">
                    <a v-if="store.can('dict:item:manage')" @click="openItemModal(record)">{{ store.permName('dict:item:manage:edit', '编辑') }}</a>
                    <a
                      v-if="store.can('dict:item:manage') && record.builtIn !== 1"
                      class="danger"
                      @click="removeItem(record)"
                    >{{ store.permName('dict:item:manage:delete', '删除') }}</a>
                    <a-tooltip v-else-if="record.builtIn === 1" title="内置字典项不允许删除">
                      <span class="muted">内置</span>
                    </a-tooltip>
                  </a-space>
                </template>
              </template>
            </a-table>
          </div>
        </section>
          </div>
        </a-tab-pane>

        <a-tab-pane key="all" :tab="store.permName('dict:view:all-dict-items', '全部字典项')">
          <section class="all-items-panel">
            <div class="toolbar">
              <a-select
                v-model:value="allQuery.typeCode"
                :options="typeOptions"
                allow-clear
                show-search
                option-filter-prop="label"
                placeholder="全部字典类型"
                style="width: 220px"
              />
              <a-input
                v-model:value="allQuery.keyword"
                placeholder="搜编码 / 名称 / 备注"
                allow-clear
                style="width: 220px"
                @press-enter="loadAllItems"
              />
              <a-select
                v-model:value="allQuery.status"
                :options="statusOptions"
                allow-clear
                placeholder="全部状态"
                style="width: 110px"
              />
              <a-button v-if="store.can('dict:view:query')" @click="loadAllItems">{{ store.permName('dict:view:query', '查询') }}</a-button>
              <span class="grow" />
              <a-button
                v-if="store.can('dict:item:manage')"
                type="primary"
                @click="openAllItemModal()"
              >{{ store.permName('dict:item:manage', '新建字典项') }}</a-button>
            </div>
            <div class="all-items-body ft-scroll ft-bottom">
              <a-table
                class="ft-table"
                :columns="allItemColumns"
                :data-source="allItems"
                :loading="allLoading"
                row-key="id"
                size="small"
                :pagination="{ pageSize: 20, showSizeChanger: true, showTotal: (total: number) => `共 ${total} 条` }"
                :scroll="{ x: 1000 }"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'typeName'">
                    <span>{{ record.typeName || record.typeCode }}</span>
                  </template>
                  <template v-if="column.key === 'value'">
                    <a-tooltip :title="record.value" placement="topLeft">
                      <span class="mono">{{ record.value }}</span>
                    </a-tooltip>
                  </template>
                  <template v-if="column.key === 'status'">
                    <a-switch
                      :checked="record.status === 1"
                      :disabled="!store.can('dict:item:manage') || record.builtIn === 1"
                      checked-children="启用"
                      un-checked-children="停用"
                      @change="(checked: boolean) => toggleAllItemStatus(record, checked ? 1 : 0)"
                    />
                  </template>
                  <template v-if="column.key === 'remark'">
                    <a-tooltip v-if="record.remark" :title="record.remark">
                      <span class="remark-cell">{{ formatRemark(record.remark) }}</span>
                    </a-tooltip>
                    <span v-else>-</span>
                  </template>
                  <template v-if="column.key === 'action'">
                    <a-space :size="12">
                      <a v-if="store.can('dict:item:manage')" @click="openAllItemModal(record)">{{ store.permName('dict:item:manage:edit', '编辑') }}</a>
                      <a
                        v-if="store.can('dict:item:manage') && record.builtIn !== 1"
                        class="danger"
                        @click="removeAllItem(record)"
                      >{{ store.permName('dict:item:manage:delete', '删除') }}</a>
                      <a-tooltip v-else-if="record.builtIn === 1" title="内置字典项不允许删除">
                        <span class="muted">内置</span>
                      </a-tooltip>
                    </a-space>
                  </template>
                </template>
              </a-table>
            </div>
          </section>
        </a-tab-pane>
      </a-tabs>
    </div>

    <!-- 新建/编辑类型 -->
    <a-modal
      v-model:open="typeModal.open"
      :title="typeModal.id ? '编辑字典类型' : '新建字典类型'"
      :confirm-loading="typeModal.saving"
      centered
      destroy-on-close
      @ok="submitType"
    >
      <a-form layout="vertical" style="margin-top: 12px">
        <a-form-item label="类型编码" required extra="小写字母开头，仅小写字母/数字/点/下划线/中划线，如 ehr.leave_type；保存后不可改">
          <a-input v-model:value="typeModal.form.code" :disabled="!!typeModal.id" placeholder="ehr.leave_type" />
        </a-form-item>
        <a-form-item label="名称" required>
          <a-input v-model:value="typeModal.form.name" placeholder="请假类型" />
        </a-form-item>
        <a-form-item label="归属应用" extra="选择应用后该字典仅本应用可读；留空为全局字典；内置类型的归属应用不可修改">
          <a-select
            v-model:value="typeModal.form.appCode"
            :options="appOptions"
            :disabled="isBuiltInType"
            :loading="appsLoading"
            show-search
            allow-clear
            option-filter-prop="label"
            placeholder="选择应用或留空为全局字典"
          />
        </a-form-item>
        <a-form-item label="备注">
          <a-textarea v-model:value="typeModal.form.remark" :rows="2" />
        </a-form-item>
        <a-form-item v-if="typeModal.id" label="状态">
          <a-radio-group v-model:value="typeModal.form.status">
            <a-radio-button :value="1">启用</a-radio-button>
            <a-radio-button :value="0">停用</a-radio-button>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 新建/编辑字典项 -->
    <a-modal
      v-model:open="itemModal.open"
      :title="itemModal.id ? '编辑字典项' : `新建字典项（${selected?.name || ''}）`"
      :confirm-loading="itemModal.saving"
      centered
      destroy-on-close
      @ok="submitItem"
    >
      <a-form layout="vertical" style="margin-top: 12px">
        <a-form-item v-if="!itemModal.id" label="自动生成编码">
          <a-switch
            v-model:checked="itemModal.form.autoCode"
            checked-children="自动"
            un-checked-children="手工"
          />
        </a-form-item>
        <a-form-item v-if="!itemModal.id && itemModal.form.autoCode" label="编码前缀">
          <a-input v-model:value="itemModal.form.prefix" placeholder="HR" />
          <span v-if="itemModal.form.nextValue" class="code-preview">下一个编码：{{ itemModal.form.nextValue }}</span>
        </a-form-item>
        <a-form-item label="取值" required :extra="itemModal.id ? '保存后不可改' : (itemModal.form.autoCode ? '由服务端按前缀自动生成 4 位序号' : '业务表里存的就是它；保存后不可改')">
          <a-input
            v-model:value="itemModal.form.value"
            :disabled="!!itemModal.id || itemModal.form.autoCode"
            :placeholder="itemModal.form.autoCode ? '自动生成' : 'ANNUAL'"
          />
        </a-form-item>
        <a-form-item label="显示名" required>
          <a-input v-model:value="itemModal.form.label" placeholder="年假" />
        </a-form-item>
        <a-form-item label="排序" extra="数字小的排前面">
          <a-input-number v-model:value="itemModal.form.sort" :min="0" style="width: 120px" />
        </a-form-item>
        <template v-if="isSvcItem(itemModal.form.typeCode)">
          <a-form-item label="所属分类">
            <a-select
              v-model:value="itemModal.form.svcCategory"
              :options="SVC_CATEGORY_OPTIONS"
              placeholder="选择所属分类"
              style="width: 100%"
            />
          </a-form-item>
          <a-form-item label="事项类型">
            <a-select
              v-model:value="itemModal.form.svcKind"
              :options="SVC_KIND_OPTIONS"
              placeholder="选择事项类型"
              style="width: 100%"
            />
          </a-form-item>
          <a-form-item label="事项说明" extra="展示在服务目录卡片上，例如「在职证明、收入证明等证明材料开具与领取」">
            <a-textarea v-model:value="itemModal.form.svcDesc" :rows="2" placeholder="这个事项具体包含什么" />
          </a-form-item>
          <a-form-item label="服务时效">
            <a-input v-model:value="itemModal.form.svcSla" placeholder="例如：4 小时响应 / 1 工作日解决" />
          </a-form-item>
          <a-form-item label="负责组">
            <a-input v-model:value="itemModal.form.svcOwner" placeholder="例如：IT 服务组" />
          </a-form-item>
        </template>
        <a-form-item v-else label="备注">
          <a-input v-model:value="itemModal.form.remark" />
        </a-form-item>
        <a-form-item label="状态">
          <a-radio-group v-model:value="itemModal.form.status">
            <a-radio-button :value="1">启用</a-radio-button>
            <a-radio-button :value="0">停用</a-radio-button>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 全部字典项：新建/编辑 -->
    <a-modal
      v-model:open="allItemModal.open"
      :title="allItemModal.id ? '编辑字典项' : '新建字典项'"
      :width="560"
      :confirm-loading="allItemModal.saving"
      centered
      destroy-on-close
      @ok="submitAllItem"
    >
      <a-form layout="vertical" style="margin-top: 12px">
        <a-form-item label="字典类型" required>
          <a-select
            v-model:value="allItemModal.form.typeCode"
            :options="typeOptions"
            :disabled="!!allItemModal.id"
            show-search
            option-filter-prop="label"
            placeholder="选择字典类型"
          />
        </a-form-item>
        <a-form-item v-if="!allItemModal.id" label="自动生成编码">
          <a-switch
            v-model:checked="allItemModal.form.autoCode"
            checked-children="自动"
            un-checked-children="手工"
          />
        </a-form-item>
        <a-form-item v-if="!allItemModal.id && allItemModal.form.autoCode" label="编码前缀">
          <a-input v-model:value="allItemModal.form.prefix" placeholder="HR" />
          <span v-if="allItemModal.form.nextValue" class="code-preview">下一个编码：{{ allItemModal.form.nextValue }}</span>
        </a-form-item>
        <a-form-item label="取值" required>
          <a-input
            v-model:value="allItemModal.form.value"
            :disabled="!!allItemModal.id || allItemModal.form.autoCode"
            :placeholder="allItemModal.form.autoCode ? '自动生成' : 'HR-0001'"
          />
        </a-form-item>
        <a-form-item label="显示名" required>
          <a-input v-model:value="allItemModal.form.label" placeholder="年假" />
        </a-form-item>
        <a-form-item label="排序">
          <a-input-number v-model:value="allItemModal.form.sort" :min="0" style="width: 120px" />
        </a-form-item>
        <a-form-item label="状态">
          <a-radio-group v-model:value="allItemModal.form.status">
            <a-radio-button :value="1">启用</a-radio-button>
            <a-radio-button :value="0">停用</a-radio-button>
          </a-radio-group>
        </a-form-item>
        <template v-if="isSvcItem(allItemModal.form.typeCode)">
          <a-form-item label="所属分类">
            <a-select
              v-model:value="allItemModal.form.svcCategory"
              :options="SVC_CATEGORY_OPTIONS"
              placeholder="选择所属分类"
              style="width: 100%"
            />
          </a-form-item>
          <a-form-item label="事项类型">
            <a-select
              v-model:value="allItemModal.form.svcKind"
              :options="SVC_KIND_OPTIONS"
              placeholder="选择事项类型"
              style="width: 100%"
            />
          </a-form-item>
          <a-form-item label="事项说明" extra="展示在服务目录卡片上，例如「在职证明、收入证明等证明材料开具与领取」">
            <a-textarea v-model:value="allItemModal.form.svcDesc" :rows="2" placeholder="这个事项具体包含什么" />
          </a-form-item>
          <a-form-item label="服务时效">
            <a-input v-model:value="allItemModal.form.svcSla" placeholder="例如：4 小时响应 / 1 工作日解决" />
          </a-form-item>
          <a-form-item label="负责组">
            <a-input v-model:value="allItemModal.form.svcOwner" placeholder="例如：IT 服务组" />
          </a-form-item>
        </template>
        <a-form-item v-else label="备注">
          <a-input v-model:value="allItemModal.form.remark" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Modal, message } from 'ant-design-vue'
import {
  createItem,
  createType,
  deleteItem,
  deleteType,
  listAllItems,
  listApps,
  listItems,
  listTypes,
  nextDictItemValue,
  updateItem,
  updateItemStatus,
  updateType,
  type DictItem,
  type DictItemQuery,
  type DictType,
  type AppOption
} from '@/api/settings'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const activeTab = ref('split')
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
]

/* ---------------- 服务事项 remark 结构化 ---------------- */
// service.item 的 remark 存 {"category":"IT 服务","kind":"service"}，由服务台 parseRemark 消费。
// 这里只做展示可读化与结构化录入，存储格式保持不变，服务台无需改动。
const SERVICE_ITEM_TYPE = 'service.item'
const SVC_CATEGORY_OPTIONS = ['IT 服务', '行政服务', 'HR 服务'].map((v) => ({ label: v, value: v }))
const SVC_KIND_OPTIONS = [
  { label: '通用服务', value: 'service' },
  { label: '资产报修', value: 'asset-repair' },
  { label: '办公耗材', value: 'consumable' },
  { label: '资产领用', value: 'asset-use' },
  { label: '采购申请', value: 'purchase' }
]
const SVC_KIND_LABEL: Record<string, string> = Object.fromEntries(
  SVC_KIND_OPTIONS.map((o) => [o.value, o.label])
)

function isSvcItem(typeCode?: string): boolean {
  return typeCode === SERVICE_ITEM_TYPE
}

function parseSvcMeta(remark?: string): Record<string, any> | null {
  if (!remark) return null
  try {
    const v = JSON.parse(remark)
    return v && typeof v === 'object' && !Array.isArray(v) ? v : null
  } catch {
    return null
  }
}

/** JSON 备注解析成人类可读文案；普通备注原样显示 */
function formatRemark(remark?: string): string {
  if (!remark) return ''
  const meta = parseSvcMeta(remark)
  if (!meta) return remark
  const cat = String(meta.category || meta.cat || '')
  const kindRaw = String(meta.kind || '')
  const kind = SVC_KIND_LABEL[kindRaw] || kindRaw
  const parts = [cat, kind].filter(Boolean)
  return parts.length ? parts.join(' · ') : remark
}

/** 从结构化字段拼回 remark JSON，保留其它历史键 */
function buildRemark(
  f: {
    remark: string; svcCategory?: string; svcKind?: string
    svcDesc?: string; svcSla?: string; svcOwner?: string
  },
  typeCode?: string
): string {
  if (!isSvcItem(typeCode)) return f.remark
  const meta = parseSvcMeta(f.remark) || {}
  if (f.svcCategory) meta.category = f.svcCategory
  if (f.svcKind) meta.kind = f.svcKind
  meta.desc = f.svcDesc || ''
  meta.sla = f.svcSla || ''
  meta.owner = f.svcOwner || ''
  // 月均单量为演示期写死的假数据，已停止维护并从 remark 中移除。
  delete meta.hot
  return JSON.stringify(meta)
}

/* ---------------- 字典类型（左栏） ---------------- */

const types = ref<DictType[]>([])
const typeLoading = ref(false)
const typeKeyword = ref('')
const selected = ref<DictType | null>(null)
const typeOptions = computed(() =>
  types.value.map((t) => ({ label: `${t.name}（${t.code}）`, value: t.code }))
)

const typeColumns = [
  { title: '编码', key: 'code', width: 190 },
  { title: '名称', dataIndex: 'name', key: 'name', width: 110, ellipsis: true },
  { title: '应用', key: 'appCode', width: 80 },
  { title: '项数', key: 'itemCount', width: 60 },
  { title: '状态', key: 'status', width: 70 },
  { title: '操作', key: 'action', width: 110 }
]

async function loadTypes() {
  typeLoading.value = true
  try {
    types.value = await listTypes(typeKeyword.value || undefined)
    if (selected.value) {
      const hit = types.value.find((t) => t.id === selected.value!.id)
      selected.value = hit || null
    }
    // 首次进入 / 当前选中项被搜索过滤或删除后，默认选中第一项并展示其字典项，
    // 避免右侧停留在「请选择一个字典类型」空态。
    if (!selected.value && types.value.length) {
      selected.value = types.value[0]
      await loadItems()
    }
    if (!types.value.length) {
      selected.value = null
      items.value = []
    }
  } catch (e: any) {
    message.error(e?.message || '加载字典类型失败')
  } finally {
    typeLoading.value = false
  }
}

function selectType(t: DictType) {
  selected.value = t
  loadItems()
}

/* ---------------- 字典项（右栏） ---------------- */

const items = ref<DictItem[]>([])
const itemLoading = ref(false)
const includeDisabled = ref(false)

const itemColumns = [
  { title: '取值', key: 'value', width: 130 },
  { title: '显示名', dataIndex: 'label', key: 'label', width: 100, ellipsis: true },
  { title: '排序', dataIndex: 'sort', key: 'sort', width: 60 },
  { title: '状态', key: 'status', width: 70 },
  { title: '备注', key: 'remark', width: 130, ellipsis: true },
  { title: '操作', key: 'action', width: 120 }
]

async function loadItems() {
  if (!selected.value) return
  itemLoading.value = true
  try {
    items.value = await listItems(selected.value.code, includeDisabled.value)
  } catch (e: any) {
    message.error(e?.message || '加载字典项失败')
  } finally {
    itemLoading.value = false
  }
}

/* ---------------- 类型弹窗 ---------------- */

const apps = ref<AppOption[]>([])
const appsLoading = ref(false)
const appOptions = computed(() =>
  apps.value.map((a) => ({ label: `${a.name}（${a.code}）`, value: a.code }))
)

async function loadApps() {
  appsLoading.value = true
  try {
    apps.value = await listApps()
  } catch (e: any) {
    // 拉不到清单不阻塞编辑，仅提示
    message.warning(e?.message || '应用列表加载失败，可稍后重开弹窗')
  } finally {
    appsLoading.value = false
  }
}

const typeModal = reactive({
  open: false,
  saving: false,
  id: '' as string | '',
  form: { code: '', name: '', appCode: '' as string | undefined, remark: '', status: 1 }
})

const isBuiltInType = computed(() => {
  if (!typeModal.id) return false
  return types.value.find((t) => t.id === typeModal.id)?.builtIn === 1
})

function openTypeModal(t?: DictType) {
  typeModal.id = t?.id || ''
  typeModal.form = {
    code: t?.code || '',
    name: t?.name || '',
    appCode: t?.appCode || undefined,
    remark: t?.remark || '',
    status: t?.status ?? 1
  }
  if (!apps.value.length) loadApps()
  typeModal.open = true
}

async function submitType() {
  const f = typeModal.form
  if (!f.code.trim() || !f.name.trim()) {
    message.warning('编码与名称不能为空')
    return
  }
  typeModal.saving = true
  try {
    if (typeModal.id) {
      await updateType(typeModal.id, {
        name: f.name.trim(),
        appCode: f.appCode?.trim() || null,
        remark: f.remark,
        status: f.status
      })
      message.success('字典类型已更新')
    } else {
      await createType({ code: f.code.trim(), name: f.name.trim(), appCode: f.appCode?.trim() || null, remark: f.remark })
      message.success('字典类型已创建')
    }
    typeModal.open = false
    await loadTypes()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    typeModal.saving = false
  }
}

function removeType(t: DictType) {
  Modal.confirm({
    title: `删除字典类型「${t.name}」`,
    content: '仅允许删除没有任何字典项的自定义类型；删除后不可恢复。',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    centered: true,
    onOk: async () => {
      try {
        await deleteType(t.id)
        message.success('已删除')
        if (selected.value?.id === t.id) selected.value = null
        await loadTypes()
      } catch (e: any) {
        message.error(e?.message || '删除失败')
      }
    }
  })
}

/* ---------------- 字典项弹窗 ---------------- */

const itemModal = reactive({
  open: false,
  saving: false,
  id: '' as string | '',
  form: {
    typeCode: '', value: '', label: '', sort: 0, remark: '', status: 1,
    autoCode: false, prefix: '', nextValue: '', svcCategory: '', svcKind: '',
    svcDesc: '', svcSla: '', svcOwner: ''
  }
})

function openItemModal(i?: DictItem) {
  if (!selected.value) return
  const meta = parseSvcMeta(i?.remark)
  itemModal.id = i?.id || ''
  itemModal.form = {
    typeCode: selected.value.code,
    value: i?.value || '',
    label: i?.label || '',
    sort: i?.sort ?? items.value.length + 1,
    remark: i?.remark || '',
    status: i?.status ?? 1,
    autoCode: false,
    prefix: '',
    nextValue: '',
    svcCategory: String(meta?.category || ''),
    svcKind: String(meta?.kind || ''),
    svcDesc: String(meta?.desc || ''),
    svcSla: String(meta?.sla || ''),
    svcOwner: String(meta?.owner || '')
  }
  itemModal.open = true
}

watch(
  () => [itemModal.form.autoCode, itemModal.form.typeCode, itemModal.form.prefix] as const,
  async ([autoCode, typeCode, prefix]) => {
    if (!autoCode || !typeCode || !prefix.trim()) {
      itemModal.form.nextValue = ''
      return
    }
    try {
      itemModal.form.nextValue = await nextDictItemValue(typeCode, prefix.trim())
    } catch {
      itemModal.form.nextValue = ''
    }
  }
)

async function submitItem() {
  if (!selected.value) return
  const f = itemModal.form
  if (!f.label.trim()) {
    message.warning('显示名不能为空')
    return
  }
  if (!itemModal.id && f.autoCode && !f.prefix.trim()) {
    message.warning('请填写编码前缀')
    return
  }
  if (!itemModal.id && !f.autoCode && !f.value.trim()) {
    message.warning('取值不能为空')
    return
  }
  if (isSvcItem(f.typeCode) && (!f.svcCategory || !f.svcKind)) {
    message.warning('服务事项请选择所属分类和事项类型')
    return
  }
  itemModal.saving = true
  try {
    if (itemModal.id) {
      await updateItem(itemModal.id, {
        label: f.label.trim(), sort: f.sort, remark: buildRemark(f, f.typeCode), status: f.status
      })
      message.success('字典项已更新')
    } else {
      await createItem({
        typeCode: selected.value.code,
        value: f.autoCode ? undefined : f.value.trim(),
        label: f.label.trim(),
        sort: f.sort,
        status: f.status,
        remark: buildRemark(f, f.typeCode),
        autoCode: f.autoCode,
        prefix: f.autoCode ? f.prefix.trim() : undefined
      })
      message.success('字典项已创建')
    }
    itemModal.open = false
    await Promise.all([loadItems(), loadTypes(), loadAllItemsIfActive()])
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    itemModal.saving = false
  }
}

function removeItem(i: DictItem) {
  Modal.confirm({
    title: `删除字典项「${i.label}」`,
    content: '删除后调用方将查不到这个取值，正在使用它的业务数据会退回兜底文案。确定删除？',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    centered: true,
    onOk: async () => {
      try {
        await deleteItem(i.id)
        message.success('已删除')
        await Promise.all([loadItems(), loadTypes(), loadAllItemsIfActive()])
      } catch (e: any) {
        message.error(e?.message || '删除失败')
      }
    }
  })
}

/* ---------------- 全部字典项（独立维护列表） ---------------- */

const allItems = ref<DictItem[]>([])
const allLoading = ref(false)
const allQuery = reactive<DictItemQuery>({ typeCode: undefined, keyword: '', status: undefined })

const allItemColumns = [
  { title: '字典类型', key: 'typeName', width: 170 },
  { title: '编码', key: 'value', width: 150 },
  { title: '显示名', dataIndex: 'label', key: 'label', width: 150, ellipsis: true },
  { title: '排序', dataIndex: 'sort', key: 'sort', width: 70 },
  { title: '状态', key: 'status', width: 110 },
  { title: '备注', key: 'remark', ellipsis: true },
  { title: '操作', key: 'action', width: 120, fixed: 'right' }
]

async function loadAllItems() {
  allLoading.value = true
  try {
    allItems.value = await listAllItems({
      typeCode: allQuery.typeCode || undefined,
      keyword: allQuery.keyword || undefined,
      status: allQuery.status
    })
  } catch (e: any) {
    message.error(e?.message || '加载字典项失败')
  } finally {
    allLoading.value = false
  }
}

async function loadAllItemsIfActive() {
  if (activeTab.value === 'all') await loadAllItems()
}

watch(activeTab, (tab) => {
  if (tab === 'all' && !allItems.value.length) loadAllItems()
})

const allItemModal = reactive({
  open: false,
  saving: false,
  id: '' as string | '',
  form: {
    typeCode: '' as string | undefined,
    value: '', label: '', sort: 0, remark: '', status: 1,
    autoCode: true, prefix: '', nextValue: '', svcCategory: '', svcKind: '',
    svcDesc: '', svcSla: '', svcOwner: ''
  }
})

function openAllItemModal(row?: DictItem) {
  const meta = parseSvcMeta(row?.remark)
  allItemModal.id = row?.id || ''
  allItemModal.form = {
    typeCode: row?.typeCode || allQuery.typeCode || undefined,
    value: row?.value || '',
    label: row?.label || '',
    sort: row?.sort ?? allItems.value.length + 1,
    remark: row?.remark || '',
    status: row?.status ?? 1,
    autoCode: !row,
    prefix: '',
    nextValue: '',
    svcCategory: String(meta?.category || ''),
    svcKind: String(meta?.kind || ''),
    svcDesc: String(meta?.desc || ''),
    svcSla: String(meta?.sla || ''),
    svcOwner: String(meta?.owner || '')
  }
  allItemModal.open = true
}

watch(
  () => [allItemModal.form.autoCode, allItemModal.form.typeCode, allItemModal.form.prefix] as const,
  async ([autoCode, typeCode, prefix]) => {
    if (!autoCode || !typeCode || !prefix.trim()) {
      allItemModal.form.nextValue = ''
      return
    }
    try {
      allItemModal.form.nextValue = await nextDictItemValue(typeCode, prefix.trim())
    } catch {
      allItemModal.form.nextValue = ''
    }
  }
)

async function submitAllItem() {
  const f = allItemModal.form
  if (!f.typeCode) {
    message.warning('请选择字典类型')
    return
  }
  if (!f.label.trim()) {
    message.warning('显示名不能为空')
    return
  }
  if (!allItemModal.id && f.autoCode && !f.prefix.trim()) {
    message.warning('请填写编码前缀')
    return
  }
  if (!allItemModal.id && !f.autoCode && !f.value.trim()) {
    message.warning('取值不能为空')
    return
  }
  if (isSvcItem(f.typeCode) && (!f.svcCategory || !f.svcKind)) {
    message.warning('服务事项请选择所属分类和事项类型')
    return
  }
  allItemModal.saving = true
  try {
    if (allItemModal.id) {
      await updateItem(allItemModal.id, {
        label: f.label.trim(), sort: f.sort, remark: buildRemark(f, f.typeCode), status: f.status
      })
      message.success('字典项已更新')
    } else {
      await createItem({
        typeCode: f.typeCode,
        value: f.autoCode ? undefined : f.value.trim(),
        label: f.label.trim(),
        sort: f.sort,
        status: f.status,
        remark: buildRemark(f, f.typeCode),
        autoCode: f.autoCode,
        prefix: f.autoCode ? f.prefix.trim() : undefined
      })
      message.success('字典项已创建')
    }
    allItemModal.open = false
    await Promise.all([loadAllItems(), loadTypes()])
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    allItemModal.saving = false
  }
}

async function toggleAllItemStatus(row: DictItem, status: number) {
  try {
    await updateItemStatus(row.id, status)
    message.success(status === 1 ? '已启用' : '已停用')
    await Promise.all([loadAllItems(), loadTypes(), loadItems()])
  } catch (e: any) {
    message.error(e?.message || '状态更新失败')
    await loadAllItems()
  }
}

function removeAllItem(row: DictItem) {
  Modal.confirm({
    title: `删除字典项「${row.label}」`,
    content: '删除后调用方将查不到这个取值，正在使用它的业务数据会退回兜底文案。确定删除？',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    centered: true,
    onOk: async () => {
      try {
        await deleteItem(row.id)
        message.success('已删除')
        await Promise.all([loadAllItems(), loadTypes(), loadItems()])
      } catch (e: any) {
        message.error(e?.message || '删除失败')
      }
    }
  })
}

onMounted(loadTypes)
</script>

<style scoped>
.dict-page {
  height: 100%;
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.dict-tabs {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

/* AntDV Tabs 中间还有一层 content-holder；只约束 .ant-tabs-content 不够，
   表格会把 holder 撑高，最终变成整页滚动条。 */
.dict-tabs :deep(.ant-tabs-content-holder) {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.dict-tabs :deep(.ant-tabs-content) {
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
}

.dict-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.all-items-panel {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.grow {
  flex: 1;
}

.all-items-body {
  flex: 1 1 auto;
  min-height: 0;
  overflow: auto;
  --ft-min-width: 1000px;
}

.code-preview {
  display: block;
  margin-top: 6px;
  color: var(--primary, #2f54eb);
  font-size: 12px;
}

/* 宽度跟随所在列：分栏窄列与全部字典项宽列共用，避免文案溢出压到相邻的操作列。 */
.remark-cell {
  display: block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dict-split {
  display: flex;
  gap: 12px;
  flex: 1 1 auto;
  height: 100%;
  min-height: 0;
}

.dict-split .panel {
  flex: 1 1 auto;
  min-width: 0;
  height: 100%;
}

.dict-split .panel-body {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
}

.head-sub {
  font-weight: 400;
}

.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.danger {
  color: #cf1322;
}

:deep(.type-row) {
  cursor: pointer;
}

:deep(.row-active) td {
  background: rgba(47, 84, 235, 0.08) !important;
}
</style>
