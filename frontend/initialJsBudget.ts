import { gzipSync } from 'node:zlib'
import type { Plugin } from 'vite'

// 스푼·상점·이끼풀 화면의 글자와 완료 버튼이 더해져 693_000에서 올렸어요. 남는 여유는 예전과 같은 7KB쯤이에요.
const limit = 708_000
const planner = ['PlannerApp', 'NotificationBell']
const screens = {
  login: ['LoginForm', 'LoginPreview'],
  signup: ['SignupForm'],
  survey: ['SurveyForm'],
  month: planner,
  week: [...planner, 'WeekTimeGrid'],
  day: [...planner, 'MobileDayView'],
  agenda: [...planner, 'AgendaView'],
  tasks: [...planner, 'TasksView'],
}

export function initialJsBudget(): Plugin {
  return {
    name: 'initial-js-budget',
    apply: 'build',
    enforce: 'post',
    writeBundle(_, bundle) {
      const files = new Map<string, { imports: string[]; bytes: number; gzip: number }>()
      const roots = new Set<string>()
      const lazy = new Map<string, string>()
      for (const item of Object.values(bundle)) {
        if (item.type !== 'chunk') continue
        files.set(item.fileName, {
          imports: item.imports, bytes: Buffer.byteLength(item.code), gzip: gzipSync(item.code).length,
        })
        if (item.isEntry) roots.add(item.fileName)
        if (item.isDynamicEntry) lazy.set(item.name, item.fileName)
      }
      const html = bundle['index.html']
      if (!html || html.type !== 'asset' || !roots.size) throw Error('Missing HTML or JS entry')
      for (const match of String(html.source).matchAll(/(?:src|href)="\/?([^"?]+\.js)"/g)) roots.add(match[1])
      const resolve = (name: string) => {
        const file = lazy.get(name)
        if (!file) throw Error(`Missing lazy JS: ${name}`)
        return file
      }
      for (const name of ['TeamPage', 'SettingsPage', 'GoalsPage', 'InterviewPage', 'RecommendPage', 'EventModal', 'TaskModal', 'ProfileModal']) {
        resolve(name)
      }
      for (const [screen, modules] of Object.entries(screens)) {
        const totals = ['ko', 'en', 'ja'].map(language => {
          const needed = new Set([...roots, ...modules.map(resolve)])
          if (language !== 'ko') needed.add(resolve(language))
          let bytes = 0, gzip = 0
          // Set 순회 중 추가된 공통 의존성까지 파일별로 한 번만 합산해요.
          for (const file of needed) {
            const chunk = files.get(file)
            if (!chunk) throw Error(`Unknown JS dependency: ${file}`)
            bytes += chunk.bytes
            gzip += chunk.gzip
            for (const dependency of chunk.imports) needed.add(dependency)
          }
          for (const [name, file] of lazy) {
            if (needed.has(file) && !modules.includes(name) && name !== language) {
              throw Error(`${screen}/${language}: unexpected eager import of ${name}`)
            }
          }
          if (bytes > limit) throw Error(`${screen}/${language}: ${bytes} JS bytes exceeds ${limit}`)
          return `${language} ${bytes} (${gzip})`
        })
        console.log(`Initial JS ${screen} bytes (gzip), max ${limit}: ${totals.join(', ')}`)
      }
    },
  }
}
