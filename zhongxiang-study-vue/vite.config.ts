import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  base: '/manage/',
  server: {
    port: 5175,
    strictPort: true,
    proxy: { '/manage/api': process.env.ZX_API_TARGET ?? 'http://127.0.0.1:8080' },
  },
})