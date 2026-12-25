import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

// Dev proxy: /api -> http://localhost:8080 (HLD 1.1 #9, plan doc 6.4).
// The backend owns the /api prefix itself (no servlet context-path), so the prefix is NOT rewritten.
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      // 头像等静态图片由后端 /uploads/** 提供；开发期同样走代理，数据库只存相对 URL。
      '/uploads': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  build: {
    // element-plus 经 main.ts 全量 app.use(ElementPlus) 引入，单 vendor chunk 约 940 kB；
    // 业务代码、vue-vendor、echarts 分包均已拆出且 <500 kB，故仅将该 vendor 阈值放宽到 1000 kB。
    chunkSizeWarningLimit: 1000,
    rollupOptions: {
      output: {
        manualChunks(id) {
          const p = id.replace(/\\/g, '/')
          if (!p.includes('/node_modules/')) return undefined
          if (p.includes('/node_modules/echarts/') || p.includes('/node_modules/zrender/')) {
            return 'echarts'
          }
          if (p.includes('/node_modules/element-plus/') || p.includes('/node_modules/@element-plus/')) {
            return 'element-plus'
          }
          if (
            p.includes('/node_modules/vue/') ||
            p.includes('/node_modules/@vue/') ||
            p.includes('/node_modules/vue-router/') ||
            p.includes('/node_modules/pinia/')
          ) {
            return 'vue-vendor'
          }
          return undefined
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.spec.ts'],
  },
})
