<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { firstAllowedMenuPath } from '@/config/appMenus'

const router = useRouter()
const store = useUserStore()
const fallbackPath = computed(() => firstAllowedMenuPath(store.menus, (code) => store.can(code)))
</script>

<template>
  <div class="no-access">
    <a-result status="403" title="403" sub-title="抱歉，你没有访问该页面的权限">
      <template #extra>
        <a-button v-if="fallbackPath" type="primary" @click="router.replace(fallbackPath)">返回可用页面</a-button>
        <a-button v-else type="primary" @click="router.replace('/')">返回首页</a-button>
      </template>
    </a-result>
  </div>
</template>

<style scoped>
.no-access { min-height: 60vh; display: flex; align-items: center; justify-content: center; }
</style>
