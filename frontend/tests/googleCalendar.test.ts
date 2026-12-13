// 실제 브라우저나 Google 계정이 아닌 가상 창에서 URL과 사용자 동작만 확인해요.
import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { googleCalendarDraft } from '../src/ui/utils/googleCalendar.ts'

const event: CalendarEvent = {
  id: 's-1024', title: '면접 & 점심 + #1?details=없음', date: '2027-01-01', startTime: '00:15', endTime: '10:30',
  layer: 'collab', spoons: 2, icon: 'event', address: '  서울역 &add=참석자  ', privateToMe: false,
  meetingUrl: 'https://example.invalid/secret', notes: '개인 메모', legacyLocalNote: '옛 메모', memoShared: true,
  calendarId: '개인 라벨', members: ['팀원'], remindMinutes: 10,
}

function draft(patch: Partial<CalendarEvent> = {}, place = false) {
  const value = googleCalendarDraft({ ...event, ...patch }, place)
  assert.ok(value && 'url' in value)
  return { url: new URL(value.url), defaultEnd: value.defaultEnd }
}
const dates = (patch: Partial<CalendarEvent>) => draft(patch).url.searchParams.get('dates')

test('고정된 공식 편집 주소와 허용된 키만 쓰고 특수 문자를 매개변수로 해석하지 않는다', () => {
  const { url, defaultEnd } = draft()
  assert.equal(defaultEnd, null)
  assert.equal(url.origin + url.pathname, 'https://calendar.google.com/calendar/r/eventedit')
  assert.equal(url.hash, '')
  assert.match(url.search, /^\?action=TEMPLATE&dates=20261231T151500Z%2F20270101T013000Z&stz=Asia%2FSeoul&etz=Asia%2FSeoul&text=/)
  assert.deepEqual([...url.searchParams], [
    ['action', 'TEMPLATE'], ['dates', '20261231T151500Z/20270101T013000Z'],
    ['stz', 'Asia/Seoul'], ['etz', 'Asia/Seoul'], ['text', event.title],
  ])
  assert.deepEqual([...draft({}, true).url.searchParams], [...url.searchParams, ['location', event.address!.trim()]])
  assert.equal(draft({ address: '   ' }, true).url.href, url.href)
  assert.equal(draft({ address: '잘못된\n장소' }).url.href, url.href)
})

test('서울 시각 기준으로 옛 야간 일정과 명시한 여러 날 일정을 구별하고 원본 종료를 쓴다', () => {
  assert.equal(dates({ startTime: '23:15', sourceEndTime: '00:00' }), '20270101T141500Z/20270101T150000Z')
  assert.equal(dates({ startTime: '23:15', endDate: '2027-01-04', sourceEndTime: '01:20' }), '20270101T141500Z/20270103T162000Z')
  assert.equal(dates({ date: '1988-07-01', startTime: '10:30', endTime: '11:00' }), '19880701T003000Z/19880701T010000Z')
})

test('종일은 시각 없이 윤일과 연말의 마지막 날 다음 날을 종료 경계로 쓴다', () => {
  assert.equal(dates({ isAllDay: true, date: '2028-02-29' }), '20280229/20280301')
  assert.equal(dates({ isAllDay: true, date: '2026-12-29', endDate: '2026-12-31' }), '20261229/20270101')
  assert.equal(dates({ isAllDay: true, endDate: '2028-01-01' }), '20270101/20280102')
})

test('종료 미정은 화면용 임시값을 버리고 1시간 후의 실제 종료 날짜와 한국 시각을 반환한다', () => {
  const result = draft({ sourceEndTime: null, startTime: '23:58', endTime: '23:55' })
  assert.equal(result.defaultEnd, '2027-01-02 00:58')
  assert.equal(result.url.searchParams.get('dates'), '20270101T145800Z/20270101T155800Z')
})

test('나만 보기, 팀, 공휴일과 잘못된 개인 ID에는 URL을 제공하지 않는다', () => {
  for (const patch of [{ privateToMe: true }, { id: 't-3-1024' }, { isHoliday: true }, { id: 's-' }, { id: 's-0' }]) {
    assert.equal(googleCalendarDraft({ ...event, ...patch }, true), null)
  }
})

test('유효하지 않은 날짜·시간·길이·제어 문자와 모호한 서울 시각은 거부한다', () => {
  const invalid: Partial<CalendarEvent>[] = [
    { date: '2027-02-29' }, { date: '2027-1-01' }, { date: '1899-12-31' }, { endDate: '3000-01-01' },
    { endDate: '2027-04-31', isAllDay: true }, { endDate: '2026-12-31' }, { endDate: '2028-01-02' },
    { startTime: '24:00' }, { startTime: '8:00' }, { sourceEndTime: '10:60' }, { endTime: '00:15' },
    { endTime: '00:00', endDate: event.date }, { sourceEndTime: null, endDate: '2027-01-02' },
    { date: '1988-05-08', startTime: '02:30' }, { date: '1988-10-09', startTime: '02:30' },
    { title: ' \u200B ' }, { title: 'a\n다른 줄' }, { title: 'a\uD800' }, { title: 'a\u202E' },
    { title: '𠮷'.repeat(51) }, { address: '가'.repeat(301) }, { address: '역\0앞' },
  ]
  for (const patch of invalid) {
    const value = googleCalendarDraft({ ...event, ...patch }, true)
    assert.ok(value && 'error' in value, JSON.stringify(patch))
  }
  assert.equal(draft({ title: '𠮷'.repeat(50) }).url.searchParams.get('text'), '𠮷'.repeat(50))
})

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
const opened: string[][] = []
Object.assign(win, { open: (...args: string[]) => { opened.push(args); return null } })
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, watch: null, hmr: false, ws: false } })
const { EventShareDialog } = await vite.ssrLoadModule('/src/ui/components/EventShareDialog.tsx')
const label = 'Google 캘린더에 추가'
const button = () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === label)
const toggle = () => act(async () => doc.querySelector<HTMLInputElement>('input[type=checkbox]')!.click())
const click = () => act(async () => button()!.click())
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  opened.length = 0
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })
function render(patch: Partial<CalendarEvent> = {}, mode = 'share') {
  return act(async () => root.render(createElement(EventShareDialog, {
    mode, event: { ...event, ...patch }, onClose: () => assert.fail(), onNotice: () => assert.fail(),
  })))
}

test('클릭해야만 새 창이 열리며 장소 동의·해제와 다른 일정으로의 전환이 즉시 반영된다', async () => {
  await render()
  assert.equal(doc.querySelector('[href]'), null)
  assert.doesNotMatch(doc.body.innerHTML, /calendar\.google\.com/)
  assert.match(doc.body.textContent, /URL.*방문 기록.*로그/)
  assert.match(doc.body.textContent, /직접 저장.*자동으로 업데이트되지/)
  assert.equal(opened.length, 0)
  await click()
  assert.deepEqual(opened, [[draft().url.href, '_blank', 'noopener,noreferrer']])
  await toggle()
  assert.equal(opened.length, 1)
  await click()
  assert.equal(opened[1][0], draft({}, true).url.href)
  await toggle()
  await click()
  assert.equal(opened[2][0], draft().url.href)
  await toggle()
  await render({ id: 's-1025' })
  await click()
  assert.equal(opened[3][0], draft().url.href)
  assert.ok(doc.querySelector('dialog[open]'))
})

test('종료 미정 기본값은 Google 안내에만 표시하고 기존 미리보기는 그대로 둔다', async () => {
  await render({ sourceEndTime: null, startTime: '23:58', endTime: '23:55' })
  assert.match(doc.body.textContent, /1시간.*2027-01-02 00:58.*한국 시간/)
  assert.match(doc.querySelector('textarea')!.value, /23:58 \(종료 미정\)$/)
  assert.equal(opened.length, 0)
})

test('복사 전용 모드·비공개·팀 일정에서는 숨기고, 잘못된 일정은 전송할 수 없다', async () => {
  await render({}, 'copyText')
  assert.equal(button(), undefined)
  await render({ privateToMe: true })
  assert.equal(button(), undefined)
  await render({ id: 't-1-1024' })
  assert.equal(button(), undefined)
  await render({ date: '2027-02-30' })
  assert.equal(button()!.disabled, true)
  await click()
  await render({ date: '손상', startTime: '22:00' })
  assert.equal(button(), undefined)
  assert.equal(opened.length, 0)
})

test('새 창 열기 예외는 알리고 재시도할 수 있으며 null을 실패나 저장 성공으로 간주하지 않는다', async () => {
  await render()
  const mockOpen = win.open
  try {
    win.open = () => { throw new Error('blocked') }
    await click()
    assert.match(doc.querySelector('[role=alert]')!.textContent, /팝업 설정/)
    assert.equal(opened.length, 0)
  } finally {
    win.open = mockOpen
  }
  await click()
  assert.equal(opened.length, 1)
  assert.equal(doc.querySelector('[role=alert]'), null)
  assert.ok(doc.querySelector('dialog[open]'))
})
