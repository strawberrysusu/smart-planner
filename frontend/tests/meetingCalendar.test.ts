import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement } from 'react'

const win = new Window({ url: 'http://localhost/' })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { usePlannerEvents } = await server.ssrLoadModule('/src/usePlannerEvents.ts')
const { useCalendarView } = await server.ssrLoadModule('/src/useCalendarView.ts')
const original = globalThis.fetch
after(async () => { globalThis.fetch = original; await server.close(); await win.happyDOM.close() })

async function run<T>(hook: () => T): Promise<T> {
  let value!: T
  const root = createRoot(win.document.body.appendChild(win.document.createElement('div')) as unknown as Element)
  await act(async () => root.render(createElement(() => { value = hook(); return null })))
  await act(async () => root.unmount())
  return value
}

const noop = () => {}
const me = { id: 7, nickname: '나', email: 'me@example.com' }

test('휴식 버퍼는 앞 일정의 공개 범위를 따르고, 한 번에 넣는 산책은 나만 보기다', async () => {
  const sent: { privateToMe: boolean }[] = []
  const revealed: string[] = []
  globalThis.fetch = async (_path, init) => { sent.push(JSON.parse(String(init?.body))); return Response.json({ id: 1, title: '휴식', date: '2026-12-12', startTime: '11:00', endTime: '11:15', privateToMe: true }) }
  const actions = await run(() => usePlannerEvents({
    me, scope: 'personal', selectedDate: '2026-12-12', isDesktop: true, timeZone: 'Asia/Seoul', personal: null, events: [],
    choices: { labels: [], dayLabels: [], normalizeLabelId: (id: number) => id },
    hasWalk: false, walkDate: '2026-12-12', dialogs: {}, reloadAfterChange: async () => {}, showToast: noop,
    revealEvent: (event: { calendarId: string }) => { revealed.push(event.calendarId) },
  }))
  const event = { id: 's-1', date: '2026-12-12', startTime: '10:00', endTime: '11:00', sourceEndTime: '11:00', title: '진료' }
  for (const privateToMe of [true, false]) await actions.handleAddRestBuffer({ ...event, privateToMe })
  await actions.quickAddRecovery()
  assert.deepEqual(sent.map(body => body.privateToMe), [true, false, true])
  assert.deepEqual(revealed, ['none', 'none', 'none'], '꺼 둔 라벨이어도 방금 넣은 일정은 보이게 한다')
})

test('일정 저장이 거절되면 서버 안내를 그대로 돌려줘 입력 창에 남긴다', async () => {
  const toasts: string[] = []
  globalThis.fetch = async () => Response.json({ code: 'REMINDER_IN_PAST', message: '알림 시각이 이미 지났어요.' }, { status: 400 })
  const actions = await run(() => usePlannerEvents({
    me, scope: 'personal', selectedDate: '2026-12-12', isDesktop: true, timeZone: 'Asia/Seoul', personal: null, events: [],
    choices: { labels: [], dayLabels: [], normalizeLabelId: (id: number) => id }, dayLabelId: null,
    hasWalk: false, walkDate: '2026-12-12',
    dialogs: { editingSeries: null, editingRevision: { current: null }, duplicateFrom: null,
      beginCreateEvent: noop, beginEditEvent: noop, askScope: async () => null },
    rememberLabel: noop, showToast: (message: string) => { toasts.push(message) }, reloadAfterChange: async () => {},
    setLoadError: noop, setSelectedEventId: noop, setDesktopPanelOpen: noop, openPanel: noop, closePanel: noop, showSavedEvent: noop,
  }))
  const result = await actions.handleSaveEvent({
    title: '치과', date: '2026-12-12', endDate: '2026-12-12', startTime: '10:00', endTime: '11:00',
    isAllDay: false, calendarId: 'none', layer: 'focus', spoons: 0, icon: 'event', notes: '', privateToMe: true,
  })
  assert.equal(result, '알림 시각이 이미 지났어요.')
  assert.deepEqual(toasts, [])
})

test('수락한 모임은 고칠 수 없는 일정으로 내 달력에 보이고 스푼에는 더하지 않는다', async () => {
  const personal = { month: '2026-12', labels: [], dayLabels: [], schedules: [],
    meetings: [{ id: 42, host: '민수', date: '2026-12-12', start: '12:00:00', endDate: null, end: null }] }
  const view = await run(() => useCalendarView({
    me, scope: 'personal', month: '2026-12', selectedDate: '2026-12-12', language: 'ko', timeZone: 'Asia/Seoul',
    personal, sharedMonth: null, team: null, teamMonth: null, visibleLayers: { focus: true, collab: true, recovery: true },
    calendarChoices: {}, memberChoices: {}, showHolidays: true, showMyEvents: true, showTeamEvents: true,
    rightPanelOpen: false, fromSearch: false, selectedEventId: null, weekDates: ['2026-12-12'], dailyCapacity: 10, tasks: [],
  }))
  assert.equal(view.selectedDayEvents.length, 1)
  const [meeting] = view.selectedDayEvents
  assert.deepEqual([meeting.id, meeting.title, meeting.startTime, meeting.endTime, meeting.spoons],
    ['t-meeting-42', '민수님의 모임', '12:00', '13:00', 0])
})

test('팀 전환 뒤 새 모임 조회가 실패해도 이전 팀 모임은 보이지 않는다', async () => {
  const { useCalendarData } = await server.ssrLoadModule('/src/useCalendarData.ts')
  const root = createRoot(win.document.body.appendChild(win.document.createElement('div')) as unknown as Element)
  let teamId = 1
  globalThis.fetch = async path => {
    if (String(path).startsWith('/api/teams/me')) return Response.json({ team: { id: teamId } })
    if (String(path).includes('/collab/meetings')) return teamId === 1
      ? Response.json([{ id: 42 }]) : new Response(null, { status: 503 })
    return Response.json({ month: '2026-12', schedules: [], labels: [], dayLabels: [] })
  }
  function Calendar() {
    const { personal } = useCalendarData({
      scope: 'personal', month: '2026-12', gridDates: null, timeZone: 'Asia/Seoul',
      userId: 1, teamReloadKey: teamId, reloadTeam: noop, onlineRetryKey: 0, showToast: noop, onTeamsChanged: noop,
    })
    return String(personal?.meetings?.length ?? 0)
  }
  try {
    await act(async () => root.render(createElement(Calendar)))
    assert.equal(win.document.body.lastElementChild?.textContent, '1')
    teamId++
    await act(async () => root.render(createElement(Calendar)))
    assert.equal(win.document.body.lastElementChild?.textContent, '0')
  } finally {
    await act(async () => root.unmount())
  }
})
