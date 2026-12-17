<template>
  <div class="loc-page">
    <div class="toolbar">
      <div class="toolbar-left">
        <a-input
          v-model:value="filters.keyword"
          allow-clear
          placeholder="搜索城市 / 地点 / 地址"
          style="width: 220px"
          @press-enter="reload"
        />
        <a-select
          v-model:value="filters.city"
          allow-clear
          show-search
          placeholder="全部城市"
          style="width: 140px"
          :options="cityOptions"
        />
        <a-tree-select
          v-model:value="filters.orgId"
          allow-clear
          show-search
          tree-node-filter-prop="title"
          placeholder="全部部门"
          style="width: 190px"
          :tree-data="orgTreeData"
        />
        <a-button @click="reload">刷新</a-button>
      </div>
      <div class="toolbar-right">
        <a-button v-if="canSave" type="primary" @click="openForm()">
          <template #icon><plus-outlined /></template>新增打卡地点
        </a-button>
      </div>
    </div>

    <section class="panel ft-grow">
      <div class="panel-body table-body ft-scroll ft-bottom">
        <a-table
          class="ft-table"
          :class="{ 'tbl-empty-mode': !loading && !rows.length }"
          table-layout="fixed"
          :columns="columns"
          :data-source="rows"
          :loading="loading"
          row-key="id"
          size="middle"
          :pagination="pagination"
          :scroll="{ x: 1240 }"
          @change="onTableChange"
        >
          <template #emptyText>
            <div class="tbl-empty"><a-empty v-if="!loading" description="暂无打卡地点配置" /></div>
          </template>
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'city'">{{ cityName(record.city) }}</template>
            <template v-else-if="column.key === 'scope'">
              <a-tag v-if="record.builtin" color="gold">城市默认 · 内置</a-tag>
              <a-tag v-else-if="record.employeeIds?.length" color="purple">
                {{ (record.employeeNames || []).join('、') || '指定员工' }}
              </a-tag>
              <a-tag v-else-if="record.orgId" color="blue">{{ record.orgName || '部门打卡点' }}</a-tag>
              <a-tag v-else>城市默认</a-tag>
            </template>
            <template v-else-if="column.key === 'point'">
              <div>{{ record.locationName }}</div>
              <div class="muted cell-sub">{{ record.address || '—' }}</div>
            </template>
            <template v-else-if="column.key === 'coordinate'">
              {{ record.longitude }}, {{ record.latitude }}
            </template>
            <template v-else-if="column.key === 'radius'">{{ record.radiusMeters }} 米</template>
            <template v-else-if="column.key === 'allowFieldwork'">
              <a-tag :color="record.allowFieldwork ? 'blue' : 'default'">
                {{ record.allowFieldwork ? '已开启' : '未开启' }}
              </a-tag>
            </template>
            <template v-else-if="column.key === 'enabled'">
              <a-tag :color="record.enabled ? 'green' : 'default'">{{ record.enabled ? '启用' : '停用' }}</a-tag>
            </template>
            <template v-else-if="column.key === 'action'">
              <div class="row-actions">
                <a v-if="canSave" class="act" @click="openForm(record)">编辑</a>
                <a-popconfirm
                  v-if="canDelete && !record.builtin"
                  title="确定删除该打卡地点？"
                  ok-text="删除"
                  cancel-text="取消"
                  @confirm="doDelete(record)"
                >
                  <a class="danger">删除</a>
                </a-popconfirm>
                <span v-else-if="record.builtin" class="muted builtin-tip">内置不可删</span>
              </div>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer
      v-model:open="formOpen"
      :title="editingId ? '编辑打卡地点' : '新增打卡地点'"
      :width="560"
      placement="right"
      destroy-on-close
    >
      <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
        <a-form-item label="城市" name="city">
          <a-select v-model:value="form.city" show-search placeholder="请选择城市" :options="cityOptions" />
        </a-form-item>
        <a-form-item label="适用范围">
          <a-radio-group v-model:value="formScope" :disabled="!!editingBuiltin">
            <a-radio value="city">城市默认点（无部门/个人配置时兜底）</a-radio>
            <a-radio value="dept">指定部门（对部门及下级生效）</a-radio>
            <a-radio value="person">指定员工（优先级最高）</a-radio>
          </a-radio-group>
        </a-form-item>
        <a-form-item v-if="formScope === 'dept'" label="选择部门" name="orgId">
          <a-tree-select
            v-model:value="form.orgId"
            allow-clear
            show-search
            tree-node-filter-prop="title"
            placeholder="请选择部门"
            :tree-data="filteredOrgTree"
          />
          <div v-if="form.city && !filteredOrgTree.length" class="muted field-hint">当前城市下暂无可选部门</div>
        </a-form-item>
        <a-form-item v-if="formScope === 'person'" label="选择员工" name="employeeIds">
          <a-input
            :value="selectedEmployeeNames"
            readonly
            placeholder="点击选择员工，可多选"
            class="pointer-input"
            @click="employeePickerOpen = true"
          />
          <div class="muted field-hint">个人打卡点优先级高于部门与城市默认点；同一地点可指定多名员工。</div>
        </a-form-item>
        <div v-if="editingBuiltin" class="builtin-note">
          这是内置城市默认点，不可删除，也不能改成部门或个人配置；可修改坐标、范围与外勤开关。
        </div>
        <a-form-item label="打卡地点" name="locationName">
          <a-input v-model:value="form.locationName" placeholder="如：西安研发中心" :maxlength="60" />
        </a-form-item>
        <a-form-item label="详细地址" name="address">
          <a-input v-model:value="form.address" placeholder="请输入办公地址" :maxlength="200" />
        </a-form-item>
        <a-form-item label="经度" name="longitude">
          <a-input-number v-model:value="form.longitude" :min="-180" :max="180" :precision="7" style="width:100%" placeholder="如：108.9398000" />
        </a-form-item>
        <a-form-item label="纬度" name="latitude">
          <a-input-number v-model:value="form.latitude" :min="-90" :max="90" :precision="7" style="width:100%" placeholder="如：34.2298000" />
        </a-form-item>
        <a-form-item label="地图选点">
          <a-button @click="mapOpen = true">打开地图选择</a-button>
          <div class="muted field-hint">点击地图取点后自动回填经纬度与详细地址（腾讯地图 GCJ-02）。</div>
        </a-form-item>
        <a-form-item label="打卡范围" name="radiusMeters">
          <a-input-number v-model:value="form.radiusMeters" :min="1" :max="100000" style="width:100%" addon-after="米" />
        </a-form-item>
        <a-form-item label="允许外勤打卡">
          <a-switch v-model:checked="form.allowFieldwork" />
        </a-form-item>
        <a-form-item label="启用">
          <a-switch v-model:checked="form.enabled" />
        </a-form-item>
        <a-form-item label="备注" name="remark">
          <a-input v-model:value="form.remark" placeholder="选填" :maxlength="200" />
        </a-form-item>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button style="margin-right: 8px" @click="formOpen = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="submit">保存</a-button>
        </div>
      </template>
    </a-drawer>

    <AttendanceMapPicker
      v-model:open="mapOpen"
      :longitude="form.longitude"
      :latitude="form.latitude"
      :address="form.address"
      @pick="onMapPick"
    />

    <EntityPickerModal
      v-model:open="employeePickerOpen"
      title="选择员工"
      multiple
      row-key="id"
      :columns="employeeColumns"
      :initial-values="form.employeeIds || []"
      :load="loadEmployeeOptions"
      @confirm-multi="onEmployeesPicked"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import type { FormInstance } from 'ant-design-vue'
import AttendanceMapPicker from '@/components/AttendanceMapPicker.vue'
import EntityPickerModal, {
  type PickerColumn,
  type PickerLoadParams,
  type PickerResult,
  type PickerRow,
} from '@shared/components/EntityPickerModal.vue'
import {
  deleteAttendanceLocation,
  dictOptions,
  orgFlatten,
  orgTree,
  pageAttendanceLocations,
  pageEmployees,
  saveAttendanceLocation,
  type AttendanceLocationBody,
  type AttendanceLocationItem,
  type DictOption,
  type OrgNode,
} from '@/api/ehr'
import { useUserStore } from '@/stores/user'

type TreeNode = { title: string; value: string; city?: string; selectable?: boolean; children?: TreeNode[] }

const store = useUserStore()
const canSave = computed(() => store.can('attendance:locations:save'))
const canDelete = computed(() => store.can('attendance:locations:delete'))

const columns = [
  { title: '城市', key: 'city', width: 100 },
  { title: '适用范围', key: 'scope', width: 180 },
  { title: '打卡地点', key: 'point', width: 240 },
  { title: '经纬度', key: 'coordinate', width: 190 },
  { title: '打卡范围', key: 'radius', width: 110 },
  { title: '外勤打卡', key: 'allowFieldwork', width: 110 },
  { title: '状态', key: 'enabled', width: 90 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' },
]

const filters = reactive({ keyword: '', city: undefined as string | undefined, orgId: undefined as string | undefined })
const rows = ref<AttendanceLocationItem[]>([])
const loading = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const cityDict = ref<DictOption[]>([])
const cityOptions = computed(() => cityDict.value.map((d) => ({ label: d.label || d.value, value: d.value })))
const orgTreeData = ref<TreeNode[]>([])

// 组织节点的 city 是后端沿继承链解析后的「有效城市」（二级单位配置、下级继承），
// 因此可直接按 form.city 过滤；命中城市的节点整棵子树都可选，其余仅作为路径容器保留。
function keepSubtree(node: TreeNode): TreeNode {
  return { ...node, selectable: true, children: node.children?.map(keepSubtree) }
}
function filterOrgTreeByCity(nodes: TreeNode[], city: string): TreeNode[] {
  if (!city) return nodes
  const walk = (node: TreeNode): TreeNode | null => {
    if (node.city === city) return keepSubtree(node)
    const children = (node.children || []).map(walk).filter((n): n is TreeNode => !!n)
    if (!children.length) return null
    return { ...node, selectable: false, children }
  }
  return nodes.map(walk).filter((n): n is TreeNode => !!n)
}
function containsOrg(nodes: TreeNode[], value: string): boolean {
  return nodes.some((n) => (n.selectable !== false && n.value === value) || containsOrg(n.children || [], value))
}

const pagination = computed(() => ({
  current: page.value,
  pageSize: size.value,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

function cityName(city?: string) {
  if (!city) return '—'
  return cityDict.value.find((d) => d.value === city)?.label || city
}

function toTree(nodes: OrgNode[]): TreeNode[] {
  return (nodes || []).map((n) => ({
    title: n.name,
    value: n.id,
    city: n.city,
    children: n.children?.length ? toTree(n.children) : undefined,
  }))
}

async function loadCities() {
  cityDict.value = await dictOptions('ehr.job_city').catch(() => [])
}

async function loadOrgs() {
  const tree = await orgTree().catch(() => [] as OrgNode[])
  if (tree?.length) {
    orgTreeData.value = toTree(tree)
    return
  }
  const flat = await orgFlatten().catch(() => [] as OrgNode[])
  orgTreeData.value = (flat || []).map((n) => ({ title: n.name, value: n.id, city: n.city }))
}

async function load() {
  loading.value = true
  try {
    const data = await pageAttendanceLocations({
      city: filters.city || undefined,
      orgId: filters.orgId || undefined,
      keyword: filters.keyword || undefined,
      page: page.value,
      size: size.value,
    })
    rows.value = data.list || []
    total.value = data.total || 0
  } catch (e: any) {
    message.error(e?.message || '加载打卡地点失败')
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  void load()
}

function onTableChange(p: any) {
  page.value = p.current || 1
  size.value = p.pageSize || 20
  void load()
}

const formOpen = ref(false)
const mapOpen = ref(false)
const saving = ref(false)
const editingId = ref<string | null>(null)
const editingBuiltin = ref(false)
const formScope = ref<'city' | 'dept' | 'person'>('city')
const formRef = ref<FormInstance>()
const employeePickerOpen = ref(false)
const selectedEmployees = ref<PickerRow[]>([])
const selectedEmployeeNames = computed(() => selectedEmployees.value.map((e) => e.name).join('、'))
const employeeColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', key: 'name', width: 120 },
  { title: '工号', dataIndex: 'empNo', key: 'empNo', width: 140 },
  { title: '部门', dataIndex: 'orgName', key: 'orgName', ellipsis: true },
]

async function loadEmployeeOptions(params: PickerLoadParams): Promise<PickerResult> {
  const data = await pageEmployees({
    keyword: params.keyword || undefined,
    page: params.page,
    size: params.size,
  })
  return { records: data.list || [], total: data.total || 0 }
}

const emptyForm = (): AttendanceLocationBody => ({
  city: '',
  orgId: null,
  employeeIds: null,
  locationName: '',
  address: '',
  longitude: undefined as unknown as number,
  latitude: undefined as unknown as number,
  radiusMeters: 500,
  allowFieldwork: false,
  enabled: true,
  remark: '',
})
const form = reactive<AttendanceLocationBody>(emptyForm())

const filteredOrgTree = computed(() => filterOrgTreeByCity(orgTreeData.value, form.city || ''))
// 城市变更后，若已选部门不在新城市的可选树里则清空，避免城市/部门错配。
watch(() => form.city, () => {
  if (form.orgId && !containsOrg(filteredOrgTree.value, form.orgId)) form.orgId = null
})

function onEmployeesPicked(rows: PickerRow[]) {
  selectedEmployees.value = rows
  form.employeeIds = rows.map((row) => String(row.id))
}

const rules = computed(() => ({
  city: [{ required: true, message: '请选择城市' }],
  orgId: [{ required: formScope.value === 'dept', message: '请选择部门' }],
  employeeIds: [{ required: formScope.value === 'person', message: '请选择员工' }],
  locationName: [{ required: true, message: '请输入打卡地点' }],
  longitude: [{ required: true, message: '请输入经度' }],
  latitude: [{ required: true, message: '请输入纬度' }],
  radiusMeters: [{ required: true, message: '请输入打卡范围' }],
}))

function openForm(row?: AttendanceLocationItem) {
  editingId.value = row?.id || null
  editingBuiltin.value = !!row?.builtin
  formScope.value = row?.employeeIds?.length ? 'person' : row?.orgId ? 'dept' : 'city'
  if (row?.builtin) formScope.value = 'city'
  const ids = row?.employeeIds || []
  const names = row?.employeeNames || []
  selectedEmployees.value = ids.map((id, index) => ({ id, name: names[index] || '' }))
  Object.assign(form, emptyForm(), row ? {
    id: row.id,
    city: row.city,
    orgId: row.orgId || null,
    employeeIds: ids.length ? [...ids] : null,
    locationName: row.locationName,
    address: row.address || '',
    longitude: Number(row.longitude),
    latitude: Number(row.latitude),
    radiusMeters: Number(row.radiusMeters),
    allowFieldwork: !!row.allowFieldwork,
    enabled: !!row.enabled,
    remark: row.remark || '',
  } : {})
  formRef.value?.clearValidate()
  formOpen.value = true
}

function onMapPick(value: { longitude: number; latitude: number; address: string }) {
  form.longitude = value.longitude
  form.latitude = value.latitude
  if (value.address) form.address = value.address.slice(0, 200)
}

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    await saveAttendanceLocation({
      ...form,
      orgId: formScope.value === 'dept' ? form.orgId : null,
      employeeIds: formScope.value === 'person' ? form.employeeIds : null,
    })
    message.success('保存成功')
    formOpen.value = false
    await load()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function doDelete(row: AttendanceLocationItem) {
  try {
    await deleteAttendanceLocation(row.id)
    message.success('删除成功')
    await load()
  } catch (e: any) {
    message.error(e?.message || '删除失败')
  }
}

onMounted(() => {
  void loadCities()
  void loadOrgs()
  void load()
})
</script>

<style scoped>
.loc-page { display: flex; flex-direction: column; height: 100%; min-height: 0; }
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.toolbar-left, .toolbar-right { display: flex; align-items: center; gap: 8px; }
.panel { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; }
.panel-body { flex: 1 1 0; min-height: 0; }
.row-actions { display: flex; flex-wrap: nowrap; gap: 12px; align-items: center; }
.row-actions > * { flex: 0 0 auto; }
.muted { color: #9ca3af; font-size: 12px; }
.cell-sub { margin-top: 2px; }
.builtin-tip { font-size: 12px; }
.builtin-note {
  margin: 0 0 16px; padding: 10px 12px; border-radius: 6px;
  background: #fffbe6; border: 1px solid #ffe58f; color: #ad6800; font-size: 13px; line-height: 1.6;
}
.field-hint { margin-top: 6px; font-size: 12px; }
.pointer-input { cursor: pointer; }
.pointer-input :deep(.ant-input) { cursor: pointer; }
.drawer-footer { display: flex; justify-content: flex-end; }
</style>
