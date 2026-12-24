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

async function watchTeam() {
  const win = new Window({ url: 'http://localhost/' })
  const doc = win.document
  Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
  const { useCalendarData } = await vite.ssrLoadModule('/src/useCalendarData.ts')
  const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
  setCurrentUserId(1)
  const root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
  const original = globalThis.fetch
  const timers = new Map<unknown, () => void>()
  const start = win.setInterval.bind(win)
  const stop = win.clearInterval.bind(win)
  win.setInterval = (callback, ms) => {
    const timer = start(callback, ms)
    if (ms === 30_000) timers.set(timer, () => { callback() })
    return timer
  }
  win.clearInterval = timer => { timers.delete(timer); stop(timer) }

  const calls: { month: string; background: boolean }[] = []
  const toasts: string[] = []
  const state = {
    renders: 0, teamReloads: 0, teamReads: 0, members: [1, 2], timers, calls, toasts,
    events: { '2026-12': ['회의'], '2027-01': ['신년회'] } as Record<string, string[]>,
    answer: undefined as undefined | (() => Response | Promise<Response>),
  }
  const month = (name: string) => Response.json({ teamId: 5, month: name, members: state.members.map(userId => ({
    userId, nickname: `팀원${userId}`, labels: [], dayLabels: [], schedules: userId !== 2 ? [] : (state.events[name] ?? []).map((title, i) => ({
      id: Number(name.slice(5)) * 10 + i, date: name + (name === '2026-12' ? '-31' : '-01'), title, startTime: '10:00', endTime: '11:00', privateToMe: false,
    })),
  })) })
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') {
      state.teamReads++
      return Response.json({ team: { id: 5, name: '팀', members: [1, 2].map(id => ({ id, nickname: `팀원${id}` })) } })
    }
    if (url.pathname !== '/api/teams/calendar') return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    calls.push({ month: url.searchParams.get('month')!, background: new Headers(init?.headers).get('X-Planner-Background') === '1' })
    return await state.answer?.() ?? month(url.searchParams.get('month')!)
  }
  const reloadTeam = () => { state.teamReloads++ }
  const showToast = (text: string) => { toasts.push(text) }
  const noop = () => {}
  const grid = ['2026-12-31', '2027-01-01']
  function Calendar({ name }: { name: string }) {
    state.renders++
    const { teamMonth, loadError } = useCalendarData({
      userId: 1, scope: 'team', month: name, gridDates: grid, timeZone: 'Asia/Seoul',
      teamReloadKey: 0, reloadTeam, onlineRetryKey: 0, showToast, onTeamsChanged: noop,
    })
    return JSON.stringify({
      titles: teamMonth?.members.flatMap((member: { schedules: { title: string }[] }) => member.schedules.map(row => row.title)), loadError,
    })
  }
  const show = (name: string) => act(async () => root.render(createElement(Calendar, { name })))
  await show('2026-12')
  return {
    state, show, month,
    screen: () => JSON.parse(doc.body.textContent) as { titles?: string[]; loadError: string },
    tick: () => act(async () => { for (const run of [...timers.values()]) run() }),
    visibility: (hidden: boolean) => act(async () => {
      Object.defineProperty(doc, 'hidden', { configurable: true, value: hidden })
      doc.dispatchEvent(new win.Event('visibilitychange'))
    }),
    switchAccount: () => setCurrentUserId(2),
    unmount: () => act(async () => root.unmount()),
    async close() {
      setCurrentUserId(null)
      globalThis.fetch = original
      await vite.close()
      await win.happyDOM.close()
    },
  }
}

test('열어 둔 팀 달력은 30초마다, 탭으로 돌아올 때 조용히 다시 읽고 바뀐 것이 없으면 다시 그리지 않는다', async () => {
  const { state, screen, tick, visibility, unmount, close } = await watchTeam()
  try {
    assert.deepEqual(screen(), { titles: ['회의', '신년회'], loadError: '' })
    assert.deepEqual(state.calls, [{ month: '2027-01', background: false }, { month: '2026-12', background: false }])

    state.calls.length = 0
    const renders = state.renders
    await tick()
    assert.deepEqual(state.calls.map(call => call.month).sort(), ['2026-12', '2027-01'])
    assert.ok(state.calls.every(call => call.background), '세션을 늘리지 않는 조회여야 한다')
    assert.equal(state.renders, renders, '바뀐 것이 없으면 다시 그리지 않는다')

    state.events = { '2026-12': ['회의', '새 약속'], '2027-01': ['신년회', '새해 약속'] }
    await tick()
    assert.deepEqual(screen().titles, ['회의', '새 약속', '신년회', '새해 약속'])

    state.calls.length = 0
    state.events = { '2026-12': ['회의'], '2027-01': [] }
    await visibility(true)
    await tick()
    assert.deepEqual(state.calls, [], '숨긴 탭에서는 묻지 않는다')
    assert.deepEqual(screen().titles, ['회의', '새 약속', '신년회', '새해 약속'])
    await visibility(false)
    assert.equal(state.calls.length, 2)
    assert.deepEqual(screen(), { titles: ['회의'], loadError: '' }, '나만 보기로 바꾼 일정은 돌아오면 사라진다')

    assert.equal(state.timers.size, 2)
    state.calls.length = 0
    await unmount()
    await visibility(false)
    assert.equal(state.timers.size, 0)
    assert.deepEqual(state.calls, [])
  } finally {
    await unmount()
    await close()
  }
})

test('뒤에서 읽다 실패하면 보던 팀 달력을 두고, 겹쳐 묻거나 달·계정을 바꾼 뒤 늦은 답을 쓰지 않는다', async () => {
  const { state, show, month, screen, tick, switchAccount, unmount, close } = await watchTeam()
  try {
    state.answer = () => Response.json({ message: '서버 점검 중' }, { status: 503 })
    await tick()
    assert.deepEqual(screen(), { titles: ['회의', '신년회'], loadError: '' })
    assert.deepEqual(state.toasts, [])
    assert.equal(state.teamReloads, 0)

    const slow = deferredResponse()
    state.answer = () => slow.promise.then(response => response.clone())
    state.calls.length = 0
    await tick()
    await tick()
    assert.equal(state.calls.length, 2, '앞 요청이 끝나기 전에는 또 묻지 않는다')
    state.answer = undefined
    await show('2027-01')
    assert.deepEqual(screen().titles, ['신년회', '회의'])
    state.events = { '2026-12': ['늦은 답'], '2027-01': ['늦은 답'] }
    await act(async () => slow.resolve(month('2026-12')))
    assert.deepEqual(screen(), { titles: ['신년회', '회의'], loadError: '' })

    const stale = deferredResponse()
    state.answer = () => stale.promise.then(response => response.clone())
    await tick()
    switchAccount()
    await act(async () => stale.resolve(month('2027-01')))
    assert.deepEqual(screen(), { titles: ['신년회', '회의'], loadError: '' })
  } finally {
    await unmount()
    await close()
  }
})

test('처음 읽기에 실패한 팀 달력은 다음 조회가 되면 안내를 지우고, 팀에서 빠졌으면 팀을 다시 읽는다', async () => {
  const { state, show, screen, tick, unmount, close } = await watchTeam()
  try {
    state.answer = () => Response.json({ message: '서버 점검 중' }, { status: 503 })
    await show('2027-02')
    assert.deepEqual(screen(), { loadError: '서버 점검 중' })
    state.answer = undefined
    state.events['2027-02'] = ['졸업식']
    await tick()
    assert.equal(screen().loadError, '')
    assert.ok(screen().titles?.includes('졸업식'))

    state.answer = () => Response.json({ message: '팀 정보가 바뀌었습니다.' }, { status: 404 })
    await tick()
    assert.equal(state.teamReloads, 1)
    assert.equal(screen().loadError, '')
  } finally {
    await unmount()
    await close()
  }
})

test('뒤에서 읽은 팀 달력의 팀원이 바뀌었을 때만 팀을 한 번 다시 읽는다', async () => {
  const { state, tick, unmount, close } = await watchTeam()
  try {
    state.events['2026-12'] = ['회의', '새 약속']
    await tick()
    assert.equal(state.teamReads, 1)
    state.members = [1, 2, 3]
    for (let i = 0; i < 3; i++) await tick()
    assert.equal(state.teamReads, 2, '두 응답의 팀원이 계속 달라도 되풀이해 묻지 않는다')
    assert.equal(state.teamReloads, 0)
  } finally {
    await unmount()
    await close()
  }
})
