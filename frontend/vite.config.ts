import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      // 화면 서버(5173)에 /api 로 시작하는 요청이 오면 스프링 서버(8080)로 대신 보낸다
      '/api': 'http://localhost:8080',
    },
  },
})
