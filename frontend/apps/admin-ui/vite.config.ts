import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'
import ElementPlus from 'unplugin-element-plus/vite'
import { elementPlusManualChunks } from '../../scripts/element-plus-chunks.mjs'

const gateway = process.env.FENGLIN_GATEWAY ?? 'http://localhost:18080'

export default defineConfig({
  plugins: [
    vue(),
    ElementPlus({}),
    Components({ resolvers: [ElementPlusResolver({ importStyle: 'css' })], directives: true, dts: false }),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': { target: gateway, changeOrigin: true },
      '/ws': { target: gateway, changeOrigin: true, ws: true },
      '/actuator': { target: gateway, changeOrigin: true },
      '/.well-known': { target: gateway, changeOrigin: true },
    },
  },
  build: {
    outDir: 'dist',
    chunkSizeWarningLimit: 500,
    rollupOptions: {
      output: { manualChunks: elementPlusManualChunks },
    },
  },
})
