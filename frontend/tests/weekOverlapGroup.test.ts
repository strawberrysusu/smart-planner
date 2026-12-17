import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { weekCards } from '../src/ui/utils/weekCards.ts'
import { slicesForDay } from '../src/ui/utils/eventDay.ts'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { WeekTimeGrid } = await server.ssrLoadModule('/src/ui/components/WeekTimeGrid.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  await act(async () => root.unmount())
  await server.close()
  await win.happyDOM.close()
})
const date = '2026-12-15'
const events: CalendarEvent[] = Array.from({ length: 8 }, (_, i) => ({
  id: `s-${i}`, title: `부하${i + 1}`, date, startTime: '10:00', endTime: '11:00',
  layer: 'focus', icon: 'work', spoons: 1, colorLabel: 'slate-blue', notes: '',
}))

test('좌우 여백 제외 24px부터 개별 카드, 24px 미만이면 연결된 구간만 합친다', () => {
  const slices = slicesForDay(events, date)
  assert.equal(weekCards(slices, 208).length, 8)
  assert.equal(weekCards(slices, 207).length, 1)
  const tail = { ...events[0], id: 'tail', startTime: '10:45', endTime: '11:30' }
  const next = { ...events[0], id: 'next', startTime: '11:30', endTime: '12:00' }
  const cards = weekCards(slicesForDay([...events, tail, next], date), 87)
  assert.equal(cards.length, 2)
  assert.ok('slices' in cards[0] && 'slice' in cards[1])
  assert.equal(cards[0].slices.length, 9)
  assert.equal(cards[0].end, 690)
  assert.equal(cards[1].slice.event, next)
})

test('주간 8건을 한 버튼으로 열고 Esc·닫기로 복귀하거나 원본 일정과 날짜를 선택한다', async () => {
  const selections: unknown[][] = []
  const noop = () => {}
  await act(async () => root.render(createElement(WeekTimeGrid, {
    events, selectedDate: date, selectedEventId: null, dailyCapacity: 10, walkAdded: true,
    visibleLayers: { focus: true, collab: true, recovery: true },
    onSelectDate: noop, onCreateAtSlot: noop, onAcceptSuggestedWalk: noop,
    onSelectEvent: (...args: unknown[]) => selections.push(args),
  })))
  assert.equal(doc.querySelectorAll('.full-week .week-heading').length, 7)
  assert.equal(doc.querySelector('.full-week .week-group-count')?.textContent, '×8')
  assert.ok(doc.querySelector('.full-week .week-axis .week-hour-short'))
  const triggers = doc.querySelectorAll<HTMLButtonElement>('button[aria-haspopup="dialog"]')
  assert.equal(triggers.length, 1)
  assert.equal(doc.querySelectorAll('.event-card').length, 0)
  const trigger = triggers[0]
  assert.match(trigger.textContent, /일정 8건/)
  const open = async () => {
    trigger.focus()
    await act(async () => trigger.click())
    assert.equal(trigger.getAttribute('aria-expanded'), 'true')
    const modal = doc.querySelector('dialog[open]')!
    const buttons = modal.querySelectorAll('button')
    assert.equal(buttons.length, 9)
    return buttons
  }
  const first = await open()
  first[1].focus()
  await act(async () => { first[1].dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true })) })
  assert.equal(doc.querySelector('dialog'), null)
  assert.equal(doc.activeElement, trigger)
  const second = await open()
  await act(async () => second[0].click())
  assert.equal(trigger.getAttribute('aria-expanded'), 'false')
  assert.equal(selections.length, 0)
  const third = await open()
  const target = [...third].find(b => b.textContent.includes(events[7].title))!
  await act(async () => target.click())
  assert.equal(selections.length, 1)
  assert.equal(selections[0][0], events[7])
  assert.equal(selections[0][1], date)
  assert.equal(doc.querySelector('dialog'), null)
})
