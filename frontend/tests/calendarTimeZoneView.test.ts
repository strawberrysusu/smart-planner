import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('시간대 변경만으로 다음 달 서울 일정이 뉴욕 월말에 나타나고 상세에 표시 기준을 밝힌다', async () => {
  const win = new Window({ url: 'http://localhost/calendar?month=2026-12&selected=2026-12-31' })
  win.happyDOM.setInnerWidth(1440)
  const doc = win.document
  const originalFetch = globalThis.fetch
  Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  const writes: string[] = []
  try {
    const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
    const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
    globalThis.fetch = async (input, init) => {
      const url = new URL(String(input), win.location.href)
      if (init?.method && init.method !== 'GET' && url.pathname.startsWith('/api/schedules')) writes.push(url.pathname)
      if (url.pathname === '/api/teams/me') return Response.json({ team: null })
      if (url.pathname === '/api/calendar') {
        const month = url.searchParams.get('month')
        const schedules = month === '2027-01' ? [{ id: 1, date: '2027-01-01', startTime: '10:00', endTime: '11:00', title: '연초 면접', privateToMe: false }] : []
        return Response.json({ month, labels: [], dayLabels: [], schedules })
      }
      return new Response(null, { status: 404 })
    }
    await act(async () => root.render(createElement(PlannerApp, {
      me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' },
      onLogout() {}, onMeChange() {},
    })))
    const chip = () => doc.querySelector<HTMLElement>('main .month-single button[title^="연초 면접"]')
    const chipDay = () => chip()?.closest('[data-restore-date]')?.getAttribute('data-restore-date')
    assert.equal(chipDay(), '2027-01-01', '이어지는 다음 달 칸에도 일정이 보인다')
    await act(async () => updatePreference('timeZone', 'America/New_York'))
    assert.equal(chipDay(), '2026-12-31')
    assert.equal(doc.querySelector('main .month-time')?.textContent, '20:00')
    const shown = chip()
    assert.ok(shown)
    assert.match(shown.title, /12월 31일/)
    await act(async () => shown.click())
    assert.match(doc.body.textContent, /America\/New_York/)
    await act(async () => updatePreference('timeZone', 'Asia/Seoul'))
    assert.equal(chipDay(), '2027-01-01')
    assert.deepEqual(writes, [])
  } finally {
    await act(async () => root.unmount())
    globalThis.fetch = originalFetch
    await vite.close()
    await win.happyDOM.close()
  }
})
