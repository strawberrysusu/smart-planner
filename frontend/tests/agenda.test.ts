import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { agendaInProgress, monthAgenda, nextAgendaSlice } from '../src/ui/utils/agenda.ts'

const base: CalendarEvent = Object.freeze({
  id: 's-1', date: '2028-02-01', startTime: '11:00', endTime: '12:00', title: '준비',
  layer: 'focus', colorLabel: 'coral-label', icon: 'event', spoons: 1, notes: '개인 메모',
})
const night = Object.freeze({ ...base, id: 's-2', date: '2028-01-31', startTime: '22:00', endTime: '02:00', title: '야간' })
const trip = Object.freeze({ ...base, id: 's-3', date: '2028-02-28', endDate: '2028-03-01', endTime: '00:00', title: '여행' })

test('윤년과 월 경계: 전월 야간은 이어지고 종료일 00시는 빠지며 여행은 두 줄이어도 한 건', () => {
  const events = Object.freeze([trip, night, { ...night, id: 's-4', endTime: '00:00' }])
  const { days, count } = monthAgenda(events, '2028-02')
  assert.equal(count, 2)
  assert.deepEqual(days.map(d => [d.iso, ...d.slices.map(s => [s.startMinute, s.endMinute])]), [
    ['2028-02-01', [0, 120]], ['2028-02-28', [660, 1440]], ['2028-02-29', [0, 1440]],
  ])
  assert.equal(days[2].slices[0].event, trip)
  assert.deepEqual(monthAgenda(events, '2028-03').days, [])
})

test('월을 통째로 가로지르는 종일은 매일 맨 앞, 나머지는 당일 시작 시각순', () => {
  const all = { ...base, id: 's-4', isAllDay: true, date: '2027-12-31', endDate: '2028-03-01' }
  const { days } = monthAgenda([base, night, all], '2028-02')
  assert.equal(days.length, 29)
  assert.deepEqual(days[0].slices.map(s => s.event.id), [all.id, night.id, base.id])
  assert.equal(monthAgenda([all], '2028-03').days.length, 1)
})

test('오늘은 현재 분 이후의 다음 약속, 다른 선택일은 그날부터 찾고 미정 종료를 진행 중으로 오인하지 않음', () => {
  const unknown = { ...base, id: 's-9', sourceEndTime: null, startTime: '10:00' }
  const { days } = monthAgenda([base, night, unknown, trip], '2028-02')
  const next = (minute: number, selected = base.date) => nextAgendaSlice(days, selected, base.date, minute)
  assert.equal(next(659)?.event, base)
  assert.equal(next(660)?.event, trip)
  assert.equal(next(661, '2028-02-29')?.date, '2028-02-29')
  assert.equal(nextAgendaSlice(days, '2028-02-29', '2028-02-29', 720), undefined)
  const [, pending, timed] = days[0].slices
  assert.equal(agendaInProgress(pending, base.date, 630), false)
  assert.equal(agendaInProgress(timed, base.date, 660), true)
  assert.equal(agendaInProgress(timed, base.date, 720), false)
})

test('이미 진행 중인 종일·야간 일정의 다음 날 구간 대신 실제 다음 시작 일정을 추천한다', () => {
  const ongoing = { ...base, isAllDay:true, endDate:'2028-02-03' }
  const shift = { ...base, id:'s-6', startTime:'22:00', endTime:'07:00', endDate:'2028-02-02' }
  const next = { ...base, id:'s-7', date:'2028-02-02' }
  const find = (events: CalendarEvent[]) => nextAgendaSlice(monthAgenda(events, '2028-02').days, base.date, base.date, 1390)
  assert.equal(find([ongoing, shift]), undefined)
  assert.equal(find([ongoing, shift, next])?.event, next)
})

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { AgendaView } = await server.ssrLoadModule('/src/ui/components/AgendaView.tsx')
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await server.close(); await win.happyDOM.close() })

async function render(props: object) {
  await act(async () => root.render(createElement(AgendaView, {
    selectedDate: '2028-02-29', today: '2028-02-01', onSelectDate() {}, events: [base, trip], ...props,
  })))
}
const rows = () => [...doc.querySelectorAll<HTMLButtonElement>('li button')]

test('선택일 점프와 처음 이동은 포커스만 바꾸고 날짜·상세·등록·메뉴는 실제 누른 날과 원본에 연결', async () => {
  const actions: unknown[][] = []
  await render({
    selectedEventId: trip.id,
    onSelectDate: (iso: string) => actions.push(['date', iso]),
    onSelectEvent: (...args: unknown[]) => actions.push(args),
    onOpenEventMenu: (...args: unknown[]) => actions.push(args),
    onCreateOnDate: (iso: string) => actions.push(['create', iso]),
  })
  const buttons = rows()
  assert.equal(buttons.length, 3)
  assert.match(doc.body.textContent, /일정 2건/)
  assert.match(buttons[2].textContent, /00:00 ~ 24:00.*여행.*전날부터/)
  assert.deepEqual(buttons.map(b => b.getAttribute('aria-current')), [null, null, 'true'])
  assert.equal(doc.querySelector('[aria-current=date]')?.getAttribute('aria-label'), '2월 1일 화요일')
  const [first, next] = doc.querySelectorAll<HTMLButtonElement>('header button')
  first.click()
  assert.equal(doc.activeElement, doc.querySelector('[aria-current=date]'))
  next.click()
  assert.equal(doc.activeElement, buttons[2])
  assert.deepEqual(actions, [])
  buttons[2].dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, key: 'F10', shiftKey: true }))
  assert.equal(actions.length, 0)
  buttons[2].dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, key: 'ContextMenu' }))
  assert.equal(actions[0][0], trip)
  assert.equal(actions[0][3], buttons[2])
  buttons[2].click()
  doc.querySelector<HTMLButtonElement>('button[aria-label="2월 28일 월요일 일정 추가"]')!.click()
  assert.deepEqual(actions.slice(1), [['date', '2028-02-29'], [trip, '2028-02-29'], ['create', trip.date]])
})

test('팀은 등록·편집 메뉴와 개인 라벨이 없으며 서버가 가린 문구·팀원명으로만 상세에 진입', async () => {
  const masked = { ...base, id: 't-4-hidden-1', title: '비공개 일정', members: ['4'], privateToMe: true,
    customLabelName: '개인 라벨', address: '개인 주소', meetingUrl: 'https://private.invalid', legacyLocalNote: '예전 메모' }
  const details: unknown[] = []
  await render({
    events: [masked], readOnly: true, members: [{ id: '4', name: '팀원A' }],
    onCreateOnDate: assert.fail, onOpenEventMenu: assert.fail, onSelectEvent: (...args: unknown[]) => details.push(...args),
  })
  assert.doesNotMatch(doc.body.innerHTML, /일정 추가|개인 메모|개인 주소|개인 라벨|예전 메모|private.invalid|aria-haspopup/)
  assert.match(rows()[0].textContent, /비공개 일정.*팀원A/)
  rows()[0].click()
  assert.deepEqual(details, [masked, base.date])
})

test('종료 미정과 개인 날짜 라벨, 필터가 숨긴 라벨, 빈 달의 선택일 등록과 읽기전용', async () => {
  const item = { ...base, sourceEndTime: null, customLabelName: '출근' }
  await render({ events: [item] })
  assert.match(doc.body.textContent, /출근.*11:00 \(종료 미정\)/)
  assert.doesNotMatch(doc.body.innerHTML, /12:00|개인 메모/)
  await render({ events: [item], dayLabels: [] })
  assert.doesNotMatch(doc.body.textContent, /출근/)
  let created = ''
  const empty = { events: [night], selectedDate: '2028-03-13', onCreateOnDate: (iso: string) => { created = iso } }
  await render(empty)
  assert.match(doc.body.textContent, /3월에 표시할 일정이 없어요/)
  doc.querySelector('button')!.click()
  assert.equal(created, empty.selectedDate)
  await render({ ...empty, readOnly: true })
  assert.equal(doc.querySelector('button'), null)
})
