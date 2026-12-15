import { defineConfig } from 'vitest/config'
import { fileURLToPath, URL } from 'node:url'

// 纯逻辑单测：不加载 uni 插件，仅配置 @ 别名与 node 环境。
export default defineConfig({
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  test: {
    environment: 'node',
    include: ['test/**/*.test.ts'],
    // 多个测试文件并行时，worker 写临时 ssr 缓存目录在部分环境会被拦截；串行执行更稳。
    fileParallelism: false,
    // config/index.ts 用 import.meta.env，给个最小 stub
    define: { 'import.meta.env': {} },
  },
})
