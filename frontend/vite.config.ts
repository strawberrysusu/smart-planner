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
      '/api': 'http://localhost:8080',
    },
  },
})
