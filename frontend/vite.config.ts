import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { initialJsBudget } from './initialJsBudget.ts'
import { pwaServiceWorker } from './pwaServiceWorker.ts'
import { project } from './src/translations/project.ts'

export default defineConfig({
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
