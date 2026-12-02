<template>
  <a-tabs v-model:active-key="tab" class="seg-tabs">
    <a-tab-pane key="stock" tab="库存台账"><ResourceTable :config="assetPages.consumables" /></a-tab-pane>
    <a-tab-pane key="out" tab="领用出库"><ResourceTable :config="assetPages.consumableOuts" /></a-tab-pane>
  </a-tabs>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import ResourceTable from '@/components/ResourceTable.vue'
import { assetPages } from '@/config/appPages'
const tab = ref('stock')
</script>
