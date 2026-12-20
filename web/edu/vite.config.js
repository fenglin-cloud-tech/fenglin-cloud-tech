import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 独立微应用：lib 方式构建为 ESM，由统一工作台在 /apps/edu 动态装载
export default defineConfig(({ command }) => ({
  plugins: [vue()],
  resolve: {
    extensions: ['.mjs', '.js', '.json', '.vue']
  },
  define: command === 'build'
    ? { 'process.env.NODE_ENV': JSON.stringify('production') }
    : {},
  server: {
    host: '0.0.0.0',
    port: 5189,
    strictPort: true,
    cors: true
  },
  preview: {
    host: '0.0.0.0',
    port: 5189,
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
      fileName: () => 'edu-app.js',
      name: 'FlEduApp'
    },
    rollupOptions: {
      output: {
        inlineDynamicImports: true,
        assetFileNames: 'edu-app.[ext]'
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
