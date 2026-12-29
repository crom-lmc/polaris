<template>
  <a-config-provider :theme="themeStore.antTheme" :locale="zhCN">
    <router-view />
    <AiFloatingAssistant />
  </a-config-provider>
</template>

<script setup lang="ts">
import AiFloatingAssistant from '@shared/components/AiFloatingAssistant.vue'
import zhCN from 'ant-design-vue/es/locale/zh_CN'
import { useThemeStore } from '@/stores/theme'

const themeStore = useThemeStore()
</script>
