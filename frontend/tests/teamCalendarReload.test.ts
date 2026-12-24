import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { deferredResponse } from './deferredResponse.ts'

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

test('팀 달력에서 바로 열거나 달을 바꿔도 일정 작성에는 내 라벨을 쓰고 팀 화면은 공유 일정만 보여 준다', async () => {
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
  const { useCalendarData } = await vite.ssrLoadModule('/src/useCalendarData.ts')
  const { useCalendarView } = await vite.ssrLoadModule('/src/useCalendarView.ts')
  const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
  const root = createRoot(win.document.body.appendChild(win.document.createElement('div')) as unknown as Element)
  const original = globalThis.fetch
  const noop = () => {}
  const me = { id: 7, nickname: '회원' }
  const january = deferredResponse()
  const april = deferredResponse()
  const mine = (month: string) => Response.json({
    month, labels: [{ id: 4, name: '수업', color: 'blue' }], dayLabels: [{ date: month + '-15', labelId: 4 }],
    schedules: [{ id: 1, date: month + '-15', title: '개인 진료', startTime: '10:00', endTime: '11:00', privateToMe: true }],
  })
  let fail = false
  globalThis.fetch = async input => {
    const url = new URL(String(input), win.location.href)
    const month = url.searchParams.get('month')!
    if (url.pathname === '/api/teams/me') return Response.json({ team: { id: 5, members: [me] } })
    if (url.pathname === '/api/calendar' && !fail) {
      if (month === '2027-01') return january.promise
      if (month === '2027-04') return april.promise
      return mine(month)
    }
    if (url.pathname === '/api/teams/calendar') return Response.json({ teamId: 5, month, members: [{
      userId: me.id, nickname: me.nickname, labels: [], dayLabels: [],
      schedules: [{ id: 2, date: month + '-15', title: '공유 회의', startTime: '11:00', endTime: '12:00', privateToMe: false }],
    }] })
    return new Response(null, { status: 503 })
  }
  function Calendar({ month, retry }: { month: string; retry: number }) {
    const options = { scope: 'team', timeZone: 'Asia/Seoul', month }
    const data = useCalendarData({
      ...options, gridDates: null, teamReloadKey: 0, reloadTeam: noop, onlineRetryKey: retry, showToast: noop,
    })
    const view = useCalendarView({
      ...options, ...data, me, language: 'ko', selectedDate: month + '-15', dailyCapacity: 10, tasks: [],
      visibleLayers: { focus: true, collab: true, recovery: true }, calendarChoices: {}, memberChoices: {},
      showHolidays: true, showMyEvents: true, showTeamEvents: true,
    })
    return JSON.stringify({
      labels: view.personalCategories.map((c: { label: string }) => c.label),
      day: view.choices.dayLabels[0]?.date, events: view.events.map((e: { title: string }) => e.title),
    })
  }
  const show = (month: string, retry = 0) => act(async () => root.render(createElement(Calendar, { month, retry })))
  const state = () => JSON.parse(win.document.body.textContent)
  try {
    setCurrentUserId(me.id)
    await show('2026-12')
    assert.deepEqual(state(), { labels: ['수업', '기타'], day: '2026-12-15', events: ['공유 회의'] })
    await show('2027-01')
    await show('2027-02')
    await act(async () => january.resolve(mine('2027-01')))
    assert.deepEqual(state(), { labels: ['수업', '기타'], day: '2027-02-15', events: ['공유 회의'] })
    fail = true
    await show('2027-03')
    assert.deepEqual(state().events, ['공유 회의'])
    assert.equal(state().day, undefined)
    fail = false
    await show('2027-03', 1)
    assert.equal(state().day, '2027-03-15')
    await show('2027-04', 1)
    setCurrentUserId(8)
    await act(async () => april.resolve(mine('2027-04')))
    assert.deepEqual(state().labels, ['기타'])
  } finally {
    await act(async () => root.unmount())
    setCurrentUserId(null)
    globalThis.fetch = original
    await vite.close()
    await win.happyDOM.close()
  }
})
