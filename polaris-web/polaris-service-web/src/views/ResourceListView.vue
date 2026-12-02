<template>
  <ResourceTable v-if="config" :config="config" />
  <a-empty v-else description="页面配置不存在" />
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ResourceTable from '@/components/ResourceTable.vue'
import { servicePages } from '@/config/appPages'
const route = useRoute()
const config = computed(() => servicePages[route.meta.page as string])
</script>
