import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const trip: CalendarEvent = Object.freeze({
  id: 's-7', title: '출장', date: '2028-02-01', endDate: '2028-02-03', startTime: '22:00', endTime: '07:00',
  layer: 'focus', colorLabel: 'teal-label', icon: 'event', spoons: 1, notes: '개인 메모',
})
const win = new Window()
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
const { AgendaView } = await server.ssrLoadModule('/src/ui/components/AgendaView.tsx')
let root: ReturnType<typeof createRoot>
beforeEach(() => { root = createRoot(doc.body.appendChild(doc.createElement('div'))) })
afterEach(async () => { await act(async () => root.unmount()); doc.body.replaceChildren() })
after(async () => { await server.close(); await win.happyDOM.close() })

async function render(events: CalendarEvent[], props: object = {}) {
  await act(async () => root.render(createElement(AgendaView, {
    events, selectedDate: '2028-02-02', today: '2028-01-15', onSelectDate() {}, ...props,
  })))
  return [...doc.querySelectorAll<HTMLButtonElement>('li button')]
}
const part = (button: HTMLButtonElement) => button.getAttribute('data-agenda-part')
function visible(button: HTMLButtonElement) {
  const copy = button.cloneNode(true)
  copy.querySelectorAll('.sr-only, [aria-hidden]').forEach(node => node.remove())
  return copy.textContent
}

test('첫날에만 전체 기간, 이후에는 일차와 마지막 시각을 표시하고 원본으로 이동한다', async () => {
  const actions: unknown[][] = []
  const rows = await render([trip], {
    selectedEventId: trip.id, onSelectDate: (iso: string) => actions.push([iso]),
    onSelectEvent: (...args: unknown[]) => actions.push(args), onOpenEventMenu: (...args: unknown[]) => actions.push(args),
  })
  assert.match(doc.body.textContent, /일정 1건/)
  assert.deepEqual(rows.map(part), ['start', 'middle', 'end'])
  assert.deepEqual(rows.map(b => b.hasAttribute('data-join-next')), [true, true, false])
  assert.deepEqual(rows.map(b => b.getAttribute('aria-current')), [null, 'true', null])
  assert.match(visible(rows[0]), /1일차.*출장.*2월 1일.*오후 10:00.*2월 3일.*오전 7:00/)
  assert.equal(visible(rows[1]), '2일차출장')
  assert.match(visible(rows[2]), /3일차 · 마지막 날.*출장.*07:00 종료/)
  assert.doesNotMatch(rows.map(visible).join(''), /00:00|24:00|전날부터/)
  assert.equal(doc.querySelectorAll('li .material-symbols-outlined').length, 1)
  const next = doc.querySelector<HTMLButtonElement>('header button[aria-label]')!
  assert.match(next.textContent, /2일 이어짐/)
  next.click()
  assert.equal(doc.activeElement, rows[1])
  rows[1].dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, key: 'F10', shiftKey: true }))
  assert.equal(actions.length, 0)
  rows[1].dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, key: 'ContextMenu' }))
  assert.equal(actions[0][0], trip)
  assert.equal(actions[0][3], rows[1])
  rows[1].click()
  assert.deepEqual(actions.slice(1), [['2028-02-02'], [trip, '2028-02-02']])
})

test('제목과 날짜가 같은 별도 ID는 시간순으로 남고 다른 원본끼리 선을 잇지 않는다', async () => {
  const other = { ...trip, id: 's-8', startTime: '23:00' }
  const opened: CalendarEvent[] = []
  const rows = await render([trip, other], { onSelectEvent: (event: CalendarEvent) => opened.push(event) })
  assert.match(doc.body.textContent, /일정 2건/)
  assert.deepEqual(rows.map(part), ['start', 'start', 'middle', 'middle', 'end', 'end'])
  assert.equal(doc.querySelector('[data-join-next]'), null)
  rows.forEach(b => b.click())
  assert.deepEqual(opened, [trip, other, trip, other, trip, other])
})

test('단일·종료 미정·다음날 자정 종료는 일반 행, 여러 날 후 자정 종료는 전날까지', async () => {
  const rows = await render([
    { ...trip, endTime: '00:00', endDate: '2028-02-02' },
    { ...trip, id: 's-8', startTime: '11:00', sourceEndTime: null },
    { ...trip, id: 's-9', startTime: '08:00', endTime: '10:00', endDate: trip.date },
  ])
  assert.deepEqual(rows.map(part), [null, null, null])
  assert.deepEqual(rows.map(visible), ['08:00 ~ 10:00출장', '11:00 (종료 미정)출장', '22:00 ~ 24:00출장'])
  const midnight = await render([{ ...trip, endTime: '00:00' }])
  assert.deepEqual(midnight.map(part), ['start', 'end'])
  assert.match(visible(midnight[1]), /2일차 · 마지막 날.*24:00 종료/)
})

test('월이 바뀌어도 이전 월 야간과 윤일을 지나는 종일은 원본 시작일 기준으로 표시한다', async () => {
  const night = { ...trip, date: '2028-01-31', endDate: undefined }
  const rows = await render([night])
  assert.deepEqual(rows.map(part), ['end'])
  assert.match(visible(rows[0]), /1월 31일.*오후 10:00.*2월 1일.*오전 7:00/)
  assert.match(visible(rows[0]), /2일차 · 마지막 날/)
  const all = { ...trip, isAllDay: true, date: '2028-02-28', endDate: '2028-03-02', endTime: '00:00' }
  assert.deepEqual((await render([all])).map(part), ['start', 'middle'])
  const march = await render([all], { selectedDate: '2028-03-01' })
  assert.deepEqual(march.map(part), ['middle', 'end'])
  assert.match(visible(march[0]), /3일차.*2월 28일.*3월 2일.*종일/)
  assert.match(visible(march[1]), /4일차 · 마지막 날/)
  assert.doesNotMatch(visible(march[1]), /종일|종료/)
})

test('팀의 이어지는 날도 가려진 제목·팀원만 사용하며 메뉴와 개인 정보가 없다', async () => {
  const masked = { ...trip, id: 't-4-hidden-1', title: '비공개 일정', members: ['4'], privateToMe: true,
    address: '개인 주소', customLabelName: '개인 라벨', meetingUrl: 'https://private.invalid' }
  const rows = await render([masked], {
    readOnly: true, members: [{ id: '4', name: '팀원A' }], onOpenEventMenu: assert.fail, onCreateOnDate: assert.fail,
  })
  for (const row of rows) assert.match(visible(row), /비공개 일정.*팀원A/)
  assert.doesNotMatch(doc.body.innerHTML, /개인 메모|개인 주소|개인 라벨|private.invalid|일정 추가|aria-haspopup/)
})

test('오늘과 선택일에 서로 다른 색의 원을 표시한다', async () => {
  for (const selectedDate of ['2028-02-02', '2028-02-01']) {
    await render([trip], { selectedDate, today: '2028-02-01' })
    const buttons = [...doc.querySelectorAll('button[aria-pressed]')]
    assert.equal(buttons.length, 3)
    buttons.forEach((button, i) => {
      const marker = button.querySelector('span')!.classList
      assert.equal(button.getAttribute('aria-current'), i === 0 ? 'date' : null)
      for (const name of ['bg-light-primary', 'dark:bg-dark-primary']) assert.equal(marker.contains(name), i === 0)
      for (const name of ['bg-light-tertiary-container', 'dark:bg-dark-tertiary', 'text-light-on-tertiary', 'dark:text-dark-on-tertiary']) {
        assert.equal(marker.contains(name), i === 1 && selectedDate === '2028-02-02')
      }
    })
  }
})
