import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 零售 POS 独立微应用：构建为 ESM 模块，由统一工作台在 /apps/pos 动态装载
export default defineConfig(({ command }) => ({
  plugins: [vue()],
  define: command === 'build'
    ? { 'process.env.NODE_ENV': JSON.stringify('production') }
    : {},
  server: {
    host: '0.0.0.0',
    port: 5190,
    strictPort: true,
    cors: true
  },
  preview: {
    host: '0.0.0.0',
    port: 5190,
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
      fileName: () => 'pos-app.js',
      name: 'FlPosApp'
    },
    rollupOptions: {
      output: {
        inlineDynamicImports: true,
        assetFileNames: 'pos-app.[ext]'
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
