<script setup lang="ts">
import AiFloatingAssistant from '@shared/components/AiFloatingAssistant.vue'
import zhCN from 'ant-design-vue/es/locale/zh_CN'
import { useThemeStore } from '@/stores/theme'

const theme = useThemeStore()
</script>

<template>
  <a-config-provider :theme="theme.antTheme" :locale="zhCN">
    <router-view />
    <AiFloatingAssistant />
  </a-config-provider>
</template>
