// 이 파일 한눈에 보기: vite.config.ts
//
// npm run dev로 개발용 화면을 켜거나 npm run build로 배포할 파일을 만들 때 Vite가 읽는 설정이에요.
// plugins는 화면을 만들 때 추가로 할 일이에요. react()는 React 화면 코드를, tailwindcss()는 스타일 작성을 도와요.
// 예를 들어 브라우저가 localhost:5173/api/auth/me에 요청하면 아래 proxy가 /api 부분을 유지한 채
// localhost:8080/api/auth/me로 전달해요. 화면만 켜면 입력 칸을 그릴 재료는 있어도 실제 회원 정보는 받을 수 없어요.
// 배포 사이트에서는 서버의 jar가 완성된 화면 파일까지 제공해요. 이 개발용 프록시를 운영 서버에서 실행하지 않아요.

import { existsSync, readFileSync } from 'node:fs'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { initialJsBudget } from './initialJsBudget.ts'
import { pwaServiceWorker } from './pwaServiceWorker.ts'
import { project } from './src/translations/project.ts'

const version = existsSync('public/version.json') ? JSON.parse(readFileSync('public/version.json', 'utf8')) : null

export default defineConfig({
  define: { __PLANNER_BUILD__: JSON.stringify(version ? version.short + ' · ' + version.run : '') },
  plugins: [react(), tailwindcss(), {
    name: 'single-language-pack',
    load(id) {
      const language = id.match(/\/src\/translations\/(en|ja)\.ts$/)?.[1]
      if (language === 'en' || language === 'ja') {
        return 'export default ' + JSON.stringify(project(language))
      }
    },
  }, initialJsBudget(), pwaServiceWorker()],
  server: {
    proxy: {
      // 화면 서버(5173)에 /api 로 시작하는 요청이 오면 스프링 서버(8080)로 대신 보낸다
      '/api': 'http://localhost:8080',
    },
  },
})
