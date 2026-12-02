<template>
  <div class="design-view">
    <AssetDesignLike :section="section" @navigate="onNavigate" />
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AssetDesignLike from '@/components/AssetDesignLike.vue'
import { bootstrapAssetData } from '@/data/assetRuntime'

const route = useRoute()
const router = useRouter()

const SECTION_BY_PATH: Record<string, string> = {
  '/dashboard': 'asset-overview',
  '/cards': 'asset-cards',
  '/inbounds': 'asset-inbound',
  '/uses': 'asset-use',
  '/consumables': 'asset-consumable',
  '/transfers': 'asset-transfer',
  '/repairs': 'asset-repair',
  '/checks': 'asset-check',
  '/depreciations': 'asset-depreciation',
  '/disposes': 'asset-dispose',
  '/reconcile': 'asset-reconcile'
}
const PATH_BY_SECTION: Record<string, string> = {
  'asset-overview': '/dashboard',
  'asset-cards': '/cards',
  'asset-inbound': '/inbounds',
  'asset-use': '/uses',
  'asset-consumable': '/consumables',
  'asset-transfer': '/transfers',
  'asset-repair': '/repairs',
  'asset-check': '/checks',
  'asset-depreciation': '/depreciations',
  'asset-dispose': '/disposes',
  'asset-loop': '/reconcile',
  'asset-reconcile': '/reconcile',
  'asset-reuse': '/dashboard',
  contract: '/dashboard'
}

const section = computed(() => SECTION_BY_PATH[route.path] || 'asset-overview')
let booted = false
onMounted(() => {
  if (booted) return
  booted = true
  void bootstrapAssetData()
})

function onNavigate(target: string) {
  const path = PATH_BY_SECTION[target] || '/dashboard'
  if (path !== route.path) void router.push(path)
}
</script>
<style scoped>
.design-view { height: 100%; min-height: 0; overflow: auto; }
</style>
