<template>
  <a-modal
    v-model:open="visible"
    title="地图选点"
    :width="780"
    :footer="null"
    :mask-closable="false"
    destroy-on-close
    @cancel="close"
  >
    <div v-if="!mapKey" class="map-guide">
      <p>尚未配置腾讯地图 Key，地图选点暂不可用，坐标仍可在表单中手动填写。</p>
      <p>启用方式：在 <code>polaris-ehr-web/.env.local</code> 中配置</p>
      <pre>VITE_TMAP_KEY=你的腾讯位置服务Key</pre>
      <p>Key 请到腾讯位置服务开放平台（lbs.qq.com）申请，并为 Key 配置域名白名单；生产环境建议由后端代理签名，避免前端明文暴露。</p>
    </div>
    <template v-else>
      <div class="map-hint">点击地图选择打卡点，坐标按 GCJ-02 回填；地址可手动修正。</div>
      <div ref="mapEl" class="map-box"></div>
      <div v-if="mapError" class="map-error">{{ mapError }}</div>
      <div class="map-footer">
        <div class="coords">
          <span>经度 <b>{{ picked?.longitude ?? '—' }}</b></span>
          <span>纬度 <b>{{ picked?.latitude ?? '—' }}</b></span>
        </div>
        <a-input v-model:value="addressText" placeholder="详细地址（逆地理编码结果可修改）" />
        <a-button type="primary" :disabled="!picked" @click="confirm">使用此位置</a-button>
      </div>
    </template>
  </a-modal>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'

type PickResult = { longitude: number; latitude: number; address: string }

const props = defineProps<{
  open: boolean
  longitude?: number | string | null
  latitude?: number | string | null
  address?: string | null
}>()
const emit = defineEmits<{
  (e: 'update:open', value: boolean): void
  (e: 'pick', value: PickResult): void
}>()

const env = (import.meta as any).env || {}
const rawKey = String(env.VITE_TMAP_KEY || '')
const mapKey = rawKey && !rawKey.includes('申请') && !rawKey.includes('Please apply') ? rawKey : ''

const visible = ref(props.open)
watch(() => props.open, (v) => { visible.value = v })
watch(visible, (v) => { emit('update:open', v); if (v) void initMap() })

const mapEl = ref<HTMLElement | null>(null)
const mapError = ref('')
const addressText = ref(props.address || '')
const picked = ref<PickResult | null>(null)
let map: any = null
let marker: any = null

let sdkPromise: Promise<any> | null = null
function loadSdk(key: string): Promise<any> {
  const TMap = (window as any).TMap
  if (TMap) return Promise.resolve(TMap)
  if (sdkPromise) return sdkPromise
  sdkPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = `https://map.qq.com/api/gljs?v=1.exp&libraries=service&key=${encodeURIComponent(key)}`
    script.async = true
    script.onload = () => resolve((window as any).TMap)
    script.onerror = () => reject(new Error('腾讯地图脚本加载失败，请检查网络与 Key'))
    document.head.appendChild(script)
  })
  return sdkPromise
}

const PIN_SVG = '<svg xmlns="http://www.w3.org/2000/svg" width="24" height="32" viewBox="0 0 24 32">' +
  '<path fill="#2f54eb" d="M12 0C5.4 0 0 5.4 0 12c0 9 12 20 12 20s12-11 12-20C24 5.4 18.6 0 12 0z"/>' +
  '<circle cx="12" cy="12" r="4" fill="#fff"/></svg>'

async function initMap() {
  if (!mapKey) return
  mapError.value = ''
  addressText.value = props.address || ''
  picked.value = null
  // 弹窗 + destroy-on-close 会让地图容器延迟挂载，等容器就绪再初始化
  for (let i = 0; i < 10 && !mapEl.value; i += 1) {
    await nextTick()
    await new Promise((resolve) => setTimeout(resolve, 50))
  }
  if (!mapEl.value) {
    mapError.value = '地图容器未就绪，请关闭后重试'
    return
  }
  try {
    const TMap = await loadSdk(mapKey)
    const lat = Number(props.latitude) || 39.9800000
    const lng = Number(props.longitude) || 116.3100000
    const center = new TMap.LatLng(lat, lng)
    map = new TMap.Map(mapEl.value, { center, zoom: 15 })
    marker = new TMap.MultiMarker({
      map,
      styles: {
        pin: new TMap.MarkerStyle({
          width: 24,
          height: 32,
          anchor: { x: 12, y: 32 },
          src: 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(PIN_SVG),
        }),
      },
      geometries: [],
    })
    if (Number(props.latitude) && Number(props.longitude)) {
      marker.updateGeometries([{ id: 'picked', styleId: 'pin', position: center }])
      picked.value = { longitude: lng, latitude: lat, address: props.address || '' }
    }
    map.on('click', (evt: any) => {
      const point = evt?.latLng
      if (!point) return
      const latitude = Number(point.getLat())
      const longitude = Number(point.getLng())
      picked.value = { longitude, latitude, address: addressText.value }
      map.setCenter(point)
      marker.updateGeometries([{ id: 'picked', styleId: 'pin', position: point }])
      void reverseGeocode(TMap, latitude, longitude)
    })
  } catch (e: any) {
    mapError.value = e?.message || '地图初始化失败'
  }
}

async function reverseGeocode(TMap: any, latitude: number, longitude: number) {
  try {
    const geocoder = new TMap.service.Geocoder()
    const res = await geocoder.getAddress({ location: new TMap.LatLng(latitude, longitude) })
    const address = res?.result?.address?.address
    // 连续点选时，仅当当前选点仍是本次请求坐标才回填，避免旧请求结果覆盖新点
    if (address && picked.value && picked.value.latitude === latitude && picked.value.longitude === longitude) {
      picked.value.address = address
      // 同步到输入框：confirm 提交的是 addressText，必须让它显示选中位置解析出的地址
      addressText.value = address
    }
  } catch {
    // 逆地理编码失败不影响手工输入地址
  }
}

function confirm() {
  if (!picked.value) return
  emit('pick', {
    longitude: Number(picked.value.longitude.toFixed(7)),
    latitude: Number(picked.value.latitude.toFixed(7)),
    address: addressText.value || picked.value.address || '',
  })
  close()
}

function close() {
  try { map?.destroy?.() } catch { /* ignore */ }
  map = null
  marker = null
  visible.value = false
}
</script>

<style scoped>
.map-guide { padding: 12px 4px; line-height: 1.8; color: #4b5563; }
.map-guide code, .map-guide pre { background: #f3f4f6; border-radius: 4px; padding: 2px 6px; }
.map-guide pre { padding: 10px 12px; }
.map-hint { margin-bottom: 10px; color: #6b7280; font-size: 13px; }
.map-box { width: 100%; height: 420px; border: 1px solid #e5e7eb; border-radius: 6px; }
.map-error { margin-top: 8px; color: #dc2626; font-size: 13px; }
.map-footer { display: flex; align-items: center; gap: 12px; margin-top: 12px; }
.map-footer :deep(.ant-input) { flex: 1; }
.coords { display: flex; flex-direction: column; gap: 2px; font-size: 12px; color: #6b7280; white-space: nowrap; }
.coords b { color: #111827; font-weight: 600; }
</style>
