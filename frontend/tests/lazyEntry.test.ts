import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

for (const language of ['ko', 'en', 'ja']) {
  for (const signedIn of [false, true]) {
    test(`${language} ${signedIn ? '세션 복원' : '로그인'} 직후 필요한 화면과 언어만 불러온다`, async t => {
      const win = new Window({ url: 'http://localhost/calendar', settings: { disableJavaScriptFileLoading: true } })
      const doc = win.document
      win.localStorage.setItem('smart-planner:settings:v1', JSON.stringify({ language }))
      Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
      const loaded = new Set<string>()
      const vite = await createServer({
        configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, watch: null },
        plugins: [{ name: 'record-loaded-modules', transform(_code, id) { loaded.add(id.split('/').pop()!) } }],
      })
      const { createRoot } = await import('react-dom/client')
      const root = createRoot(doc.body.appendChild(doc.createElement('div')))
      t.after(async () => {
        await act(async () => root.unmount())
        await vite.close()
        await win.happyDOM.close()
      })
      t.mock.method(globalThis, 'fetch', async (input: string) => {
        const url = new URL(input, win.location.href)
        if (url.pathname === '/api/auth/me') return signedIn
          ? Response.json({ id: 2, nickname: '테스트', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' })
          : new Response(null, { status: 401 })
        if (url.pathname === '/api/auth/google/config') return Response.json({ enabled: false })
        if (url.pathname === '/api/teams/me') return Response.json({ team: null })
        if (url.pathname === '/api/calendar') return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
        return new Response(null, { status: 404 })
      })
      const { default: App } = await vite.ssrLoadModule('/src/App.tsx')
      const { currentLanguage } = await vite.ssrLoadModule('/src/i18n.ts')
      const { loadLanguage } = await vite.ssrLoadModule('/src/languagePacks.ts')
      await loadLanguage(currentLanguage())
      await act(async () => root.render(createElement(App)))
      const selector = signedIn ? '.planner-root header' : '.login-layout form'
      const deadline = Date.now() + 8000
      while (!doc.querySelector(selector) && Date.now() < deadline) {
        await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
      }
      assert.ok(doc.querySelector(selector), doc.body.textContent)
      assert.equal(doc.documentElement.lang, language)
      assert.equal(loaded.has('en.ts'), language === 'en')
      assert.equal(loaded.has('ja.ts'), language === 'ja')
      assert.equal(loaded.has('PlannerApp.tsx'), signedIn)
      assert.equal(loaded.has('LoginForm.tsx'), !signedIn)
      for (const name of ['SettingsPage', 'TeamPage', 'EventModal', 'TasksView', 'WeekTimeGrid', 'SignupForm', 'SurveyForm']) {
        assert.equal(loaded.has(`${name}.tsx`), false, name)
      }
    })
  }
}
