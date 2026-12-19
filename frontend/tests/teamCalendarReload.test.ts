import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('팀원 변경 뒤 달력 조회에 실패하면 기본 화면의 이전 팀원 일정과 집계도 비운다', async () => {
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  const { useCalendarData } = await vite.ssrLoadModule('/src/useCalendarData.ts')
  const root = createRoot(win.document.body.appendChild(win.document.createElement('div')) as unknown as Element)
  const original = globalThis.fetch
  const noop = () => {}
  let removed = false
  globalThis.fetch = async path => {
    if (path === '/api/teams/me') return Response.json({ team: { id: 5, members: removed ? [{ id: 1 }] : [{ id: 1 }, { id: 2 }] } })
    if (removed) return new Response(null, { status: 503 })
    return Response.json({ teamId: 5, month: '2026-12', members: [{ userId: 1 }, { userId: 2 }] })
  }
  function Calendar() {
    const { sharedMonth, teamMonth } = useCalendarData({
      scope: 'team', month: '2026-12', gridDates: null, timeZone: 'Asia/Seoul',
      teamReloadKey: Number(removed), reloadTeam: noop, onlineRetryKey: 0, showToast: noop,
    })
    return JSON.stringify([teamMonth?.members.length, sharedMonth?.members.length])
  }
  try {
    await act(async () => root.render(createElement(Calendar)))
    assert.equal(win.document.body.textContent, '[2,2]')
    removed = true
    await act(async () => root.render(createElement(Calendar)))
    assert.equal(win.document.body.textContent, '[null,null]')
  } finally {
    await act(async () => root.unmount())
    globalThis.fetch = original
    await vite.close()
    await win.happyDOM.close()
  }
})
