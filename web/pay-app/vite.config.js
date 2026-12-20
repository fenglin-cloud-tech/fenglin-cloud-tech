import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 独立微应用：lib 方式构建为 ESM 模块，由统一工作台在 /apps/pay 动态装载
export default defineConfig(({ command }) => ({
  plugins: [vue()],
  define: command === 'build'
    ? { 'process.env.NODE_ENV': JSON.stringify('production') }
    : {},
  server: {
    host: '0.0.0.0',
    port: 5180,
    strictPort: true,
    cors: true
  },
  preview: {
    host: '0.0.0.0',
    port: 5180,
    strictPort: true,
    cors: true
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    sourcemap: false,
    lib: {
      entry: 'src/micro.js',
      formats: ['es'],
      fileName: () => 'pay-app.js',
      name: 'FlPayApp'
    },
    rollupOptions: {
      output: {
        inlineDynamicImports: true,
        assetFileNames: 'pay-app.[ext]'
      }
    }
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./vitest.setup.js'],
    include: ['src/**/*.spec.js']
  }
}))
