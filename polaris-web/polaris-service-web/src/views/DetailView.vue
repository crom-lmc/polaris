<template>
  <ResourceTable :config="config" />
</template>
<script setup lang="ts">
import { computed } from 'vue'
import ResourceTable from '@/components/ResourceTable.vue'
import { servicePages } from '@/config/appPages'
const config = computed(() => ({
  ...servicePages.tickets,
  rowActions: [{ label: '详情', path: '', perm: 'service:detail:list', detail: true }],
  editPerm: ''
}))
</script>
