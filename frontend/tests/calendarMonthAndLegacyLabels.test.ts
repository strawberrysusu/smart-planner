import { deferredResponse } from './deferredResponse.ts'
import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { calendarLabels } from '../src/dayLabelChoices.ts'

const win = new Window({ url: 'http://localhost/calendar', width: 390 })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null, ws: false } })
const { default: TeamPage } = await vite.ssrLoadModule('/src/TeamPage.tsx')
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
const { makeEvent } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const me = { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' }
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  setCurrentUserId(me.id)
})
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })
const click = async (selector: string) => {
  const button = doc.querySelector<HTMLElement>(selector)
  assert.ok(button, selector)
  await act(async () => button.click())
}
const teamMonth = (month: string, nickname: string) => Response.json({ teamId: 1, month, members: [
  { userId: me.id, nickname, labels: [], dayLabels: [], schedules: [] },
] })
async function renderTeam(reply: (month: string) => Response | Promise<Response>) {
  const requests: string[] = []
  globalThis.fetch = async input => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: { id: 1, name: '테스트팀', members: [me] } })
    if (url.pathname !== '/api/teams/calendar') return new Response(null, { status: 404 })
    const month = url.searchParams.get('month')!
    requests.push(month)
    return reply(month)
  }
  await act(async () => root.render(createElement(TeamPage, { meId: me.id, onAddEvent() {} })))
  return requests
}
const dateButton = (date: string) => `.month-cell button[aria-label^="${date} "]`
const checkMonth = (month: string, day: number) => {
  assert.equal(doc.querySelector('h2')?.textContent, month)
  assert.equal(doc.querySelector(dateButton(`${month} ${day}일`))?.getAttribute('aria-pressed'), 'true')
}
test('팀 관리: 연말 양방향 인접일을 누르면 조회 월과 제목, 격자, 선택일을 함께 바꾼다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T05:00:00Z') })
  const requests = await renderTeam(month => teamMonth(month, me.nickname))
  const newYear = dateButton('2027년 1월 1일')
  assert.equal(doc.querySelector(newYear)?.getAttribute('data-outside-month'), 'true')
  await click(newYear)
  checkMonth('2027년 1월', 1)
  assert.equal(doc.querySelector(newYear)?.hasAttribute('data-outside-month'), false)
  assert.ok(doc.querySelector(dateButton('2027년 2월 6일')))
  await click(dateButton('2026년 12월 31일'))
  checkMonth('2026년 12월', 31)
  await click(dateButton('2026년 12월 22일'))
  checkMonth('2026년 12월', 22)
  assert.deepEqual(requests, ['2026-12', '2027-01', '2026-12'])
})
test('팀 관리: 2월 뒤에 도착한 1월 응답으로 격자나 팀원을 바꾸지 않는다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T05:00:00Z') })
  const january = deferredResponse()
  const requests = await renderTeam(month => month === '2027-01' ? january.promise : teamMonth(month, '현재팀원'))
  await click(dateButton('2027년 1월 2일'))
  await click('[aria-label="다음 달"]')
  checkMonth('2027년 2월', 1)
  await act(async () => january.resolve(teamMonth('2027-01', '과거팀원')))
  checkMonth('2027년 2월', 1)
  assert.match(doc.body.textContent, /현재팀원/)
  assert.doesNotMatch(doc.body.textContent, /과거팀원/)
  assert.deepEqual(requests, ['2026-12', '2027-01', '2027-02'])
})
const labels = [{ id: 42, name: '기타', color: 'green' }, { id: 4, name: '수업', color: 'blue' }]
const date = '2026-12-15'
const row = (id: number, labelId: number, title: string) => ({ id, title, date, startTime: '10:00', endTime: '11:00', revision: 3, privateToMe: false,
  occurrenceLabel: { labelId, customName: title + '분류', customColor: 'purple' } })
const legacy = row(1, 42, '구형회차')
const modern = { ...row(2, -1, '신형회차'), date: '2026-12-16' }
const lesson = { ...row(3, 4, '일반회차'), date: '2026-12-17' }
test('구형 기타 회차는 편집 시에도 날짜와 동일한 키를 쓰고 원본 ID와 회차 이름·색을 보존한다', () => {
  const choices = calendarLabels({ labels, dayLabels: [{ date, labelId: 42 }] })
  const event = makeEvent(legacy, undefined, '2', {}, 's-1', choices.normalizeLabelId)
  assert.equal(event.calendarId, String(choices.dayLabels[0].labelId))
  assert.deepEqual(event.occurrenceLabel, { ...legacy.occurrenceLabel, labelId: -1 })
  assert.equal(legacy.occurrenceLabel.labelId, 42)
})
test('일정 도구는 복원 확인 창을 별도로 닫고 도구를 닫으면 열기 버튼으로 돌아간다', async () => {
  const { CalendarTools } = await vite.ssrLoadModule('/src/review/CalendarTools.tsx')
  const { confirmDialog } = await vite.ssrLoadModule('/src/ui/confirmDialog.ts')
  const planner = doc.createElement('div')
  doc.body.appendChild(planner)
  planner.className = 'planner-viewport'
  const anchor = planner.appendChild(doc.createElement('button'))
  let closes = 0
  globalThis.fetch = async () => Response.json([])
  await act(async () => root.render(createElement(CalendarTools, {
    initialId: null, schedules: [], anchorRef: { current: anchor }, onChanged() {}, onClose() { closes++ },
  })))
  const panel = doc.querySelector<HTMLElement>('.calendar-tools[aria-modal="true"]')!
  assert.ok(panel)
  assert.equal(planner.inert, true)
  assert.equal(panel.querySelectorAll('nav button').length, 5)
  assert.equal([...panel.querySelectorAll('nav button')].some(button => button.textContent?.includes('Google')), false)
  const pending = confirmDialog('복원할까요?')
  const cancel = doc.querySelector<HTMLElement>('.planner-confirm-cancel')!
  cancel.dispatchEvent(new win.PointerEvent('pointerdown', { bubbles: true }))
  cancel.click()
  assert.equal(await pending, false)
  assert.equal(closes, 0)
  panel.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
  assert.equal(closes, 1)
  await act(async () => root.render(null))
  assert.equal(planner.inert, false)
  assert.equal(doc.activeElement, anchor)
})

test('휴지통 복원 후 다른 날짜 라벨에 묻히지 않고 구형·신형 회차를 기타 필터 한 개로 숨기고 다시 표시한다', async () => {
  win.history.replaceState(null, '', `/calendar?month=2026-12&selected=${date}`)
  let restored = false
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar/trash/latest') return Response.json({ items: [legacy], hasMore: false })
    if (url.pathname === '/api/calendar/trash/1/restore' && init?.method === 'POST') {
      restored = true
      return new Response(null, { status: 204 })
    }
    if (url.pathname === '/api/calendar') return Response.json({ month: url.searchParams.get('month'), labels, dayLabels: [{ date, labelId: 4 }], schedules: restored ? [legacy, modern, lesson] : [modern, lesson] })
    return new Response(null, { status: 404 })
  }
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  const visible = () => [legacy, modern, lesson].filter(s => doc.querySelector(`.month-cell [title^="${s.title} ·"]`)).map(s => s.id)
  assert.deepEqual(visible(), [2, 3])
  await click('main button[aria-label="일정 도구"]')
  const trash = [...doc.querySelectorAll<HTMLElement>('.calendar-tools nav button')].find(button => button.textContent.includes('휴지통'))!
  await act(async () => trash.click())
  await click('.calendar-tools .tools-restore')
  assert.equal(restored, true)
  assert.deepEqual(visible(), [1, 2, 3])
  await click('[aria-label="기타 라벨 숨기기"]')
  assert.deepEqual(visible(), [3])
  await click('[aria-label="기타 라벨 표시"]')
  assert.deepEqual(visible(), [1, 2, 3])
})

test('현재 요청에 다른 월 자료가 오면 팀원도 갱신하지 않고 재시도할 수 있다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T05:00:00Z') })
  let retry = false
  const requests = await renderTeam(month => retry ? teamMonth(month, '정상팀원') : teamMonth('2026-11', '무효팀원'))
  assert.match(doc.body.textContent, /서버 응답을 이해하지 못했습니다/)
  assert.doesNotMatch(doc.body.textContent, /무효팀원/)
  retry = true
  const button = [...doc.querySelectorAll<HTMLElement>('button')].find(b => b.textContent === '다시 시도')
  assert.ok(button)
  await act(async () => button.click())
  checkMonth('2026년 12월', 15)
  assert.match(doc.body.textContent, /정상팀원/)
  assert.deepEqual(requests, ['2026-12', '2026-12'])
})

test('모바일 팀 관리의 제목과 오늘·내 일정 추가 동작은 두 행으로 나누고 단어를 분리하지 않는다', async () => {
  await renderTeam(month => teamMonth(month, me.nickname))
  const row = doc.querySelector('button[aria-label="이전 달"]')!.parentElement!
  assert.match(row.textContent, /오늘/)
  assert.match(row.textContent, /내 일정 추가/)
  assert.ok(row.classList.contains('whitespace-nowrap'))
  assert.ok(row.parentElement!.classList.contains('flex-col'))
  assert.ok(!row.querySelector('h2'))
})

test('팀 관리: 뒤에서 다시 읽은 응답이 다른 달 것이면 보던 달력과 팀원을 그대로 둔다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T05:00:00Z') })
  const startInterval = win.setInterval
  let tick = () => {}
  win.setInterval = (callback, ms) => {
    if (ms === 30_000) tick = () => { callback() }
    return startInterval.call(win, callback, ms)
  }
  t.after(() => { win.setInterval = startInterval })
  let wrong = false
  const requests = await renderTeam(month => wrong ? teamMonth('2026-11', '무효팀원') : teamMonth(month, '정상팀원'))
  wrong = true
  await act(async () => tick())
  assert.deepEqual(requests, ['2026-12', '2026-12'])
  checkMonth('2026년 12월', 15)
  assert.match(doc.body.textContent, /정상팀원/)
  assert.doesNotMatch(doc.body.textContent, /무효팀원|서버 응답을 이해하지 못했습니다/)
})
