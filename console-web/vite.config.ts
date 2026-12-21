import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 开发代理到自研网关；生产经 nginx 直接反代 /api
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:9000',
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: 'dist'
  }
})
