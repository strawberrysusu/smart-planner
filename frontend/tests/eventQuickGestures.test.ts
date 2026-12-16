import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const views = await Promise.all(['MonthView', 'WeekTimeGrid', 'MobileDayView'].map(async name =>
  (await server.ssrLoadModule(`/src/ui/components/${name}.tsx`))[name]))
const mobile = views[2]
const event: CalendarEvent = Object.freeze({
  id: 's-7', title: '발표 준비', date: '2026-12-11', endDate: '2026-12-13', startTime: '22:00', endTime: '07:00',
  spoons: 8, layer: 'focus', icon: 'work', notes: '',
})
const noop = () => {}
const menus: unknown[][] = []
const selections: unknown[][] = []
const props = {
  selectedDate: '2026-12-12', events: [event], dailyCapacity: 10, selectedEventId: null, walkAdded: true,
  visibleLayers: { focus: true, collab: true, recovery: true }, onCreateAtSlot: noop, onCreateOnDate: noop,
  onAcceptSuggestedWalk: noop, onSelectDate: noop,
  onSelectEvent: (...args: unknown[]) => selections.push(args),
  onOpenEventMenu: (...args: unknown[]) => menus.push(args),
}
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  menus.length = selections.length = 0
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await server.close(); await win.happyDOM.close() })

async function card(view = mobile, item = event, enabled = true) {
  await act(async () => root.render(createElement(view, {
    ...props, events: [item], onOpenEventMenu: enabled ? props.onOpenEventMenu : undefined,
  })))
  const cards = [...doc.querySelectorAll<TestElement>('button, [role=button]')].filter(el => el.textContent.includes(item.title))
  const trigger = cards[view === mobile ? 0 : 1]
  assert.ok(trigger)
  return trigger
}
const coords = { bubbles: true, cancelable: true, clientX: 36, clientY: 74 }
const context = () => new win.MouseEvent('contextmenu', { ...coords, button: 2 })
const key = (key: string) => new win.KeyboardEvent('keydown', { ...coords, key, shiftKey: key === 'F10' })
const pointer = (name: string, isPrimary = true) => new win.PointerEvent(name, { ...coords, pointerType: 'touch', isPrimary })
const touch = (name: string, count = 1, clientY = 74) => new win.TouchEvent(name, {
  ...coords, touches: Array.from({ length: count }, (_, identifier) => new win.Touch({ ...coords, identifier, clientY, target: doc.body })),
})

test('월·주·하루의 종일 및 시간 카드: 우클릭은 중간 날짜에서도 원본·좌표·카드를 전달', async () => {
  for (const view of views) {
    for (const item of [event, { ...event, isAllDay: true }]) {
      const el = await card(view, item)
      assert.equal((el.firstElementChild ?? el).dispatchEvent(context()), false)
      const [original, x, y, trigger] = menus.at(-1)!
      assert.equal(original, item)
      assert.deepEqual([x, y], [36, 74])
      assert.equal(trigger, el)
      el.click()
      assert.deepEqual(selections.at(-1), [item, props.selectedDate])
    }
  }
  assert.equal(menus.length, 6)
  assert.equal(selections.length, 6)
})

test('월·주·일 일정에서 Shift+F10은 메뉴나 선택을 실행하지 않고 일반 F10은 가로채지 않는다', async () => {
  for (const view of views) {
    for (const item of [event, { ...event, isAllDay: true }]) {
      const el = await card(view, item)
      assert.equal(el.getAttribute('aria-keyshortcuts'), 'ContextMenu')
      assert.equal(el.dispatchEvent(key('F10')), false)
      assert.equal(el.dispatchEvent(new win.KeyboardEvent('keydown', { ...coords, key: 'F10' })), true)
    }
  }
  assert.equal(menus.length, 0)
  assert.equal(selections.length, 0)
})

test('메뉴 키는 중복 없이 한 번만 열고 Enter와 공백은 원래 선택 유지', async () => {
  const el = await card()
  el.getBoundingClientRect = () => new win.DOMRect(27, 80, 45, 60)
  assert.equal(el.dispatchEvent(key('ContextMenu')), false)
  assert.equal(el.dispatchEvent(context()), false)
  assert.deepEqual(menus.at(-1)?.slice(1, 3), [27, 140])
  assert.equal(menus.length, 1)
  assert.equal(selections.length, 0)
  el.dispatchEvent(key('Enter'))
  el.dispatchEvent(key(' '))
  assert.equal(selections.length, 2)
})

test('길게 눌러 500ms에 한 번만 열고 손을 뗄 때 따라오는 클릭만 막는다', async t => {
  const el = await card()
  t.mock.timers.enable({ apis: ['setTimeout', 'Date'] })
  assert.equal(el.dispatchEvent(pointer('pointerdown')), true)
  assert.equal(el.dispatchEvent(touch('touchstart')), true)
  t.mock.timers.tick(499)
  assert.equal(menus.length, 0)
  t.mock.timers.tick(1)
  assert.equal(menus.length, 1)
  assert.deepEqual(menus[0].slice(1, 3), [36, 74])
  t.mock.timers.tick(1500)
  el.dispatchEvent(pointer('pointerup'))
  el.dispatchEvent(touch('touchend', 0))
  el.dispatchEvent(context())
  el.click()
  assert.equal(menus.length, 1)
  assert.equal(selections.length, 0)
  el.dispatchEvent(touch('touchstart'))
  el.dispatchEvent(touch('touchend', 0))
  el.click()
  t.mock.timers.tick(600)
  assert.equal(selections.length, 1)
  assert.equal(menus.length, 1)
})

test('스크롤·이동·취소·다른 영역의 두 번째 손가락은 타이머 취소, 기본 입력 보존', async t => {
  const el = await card()
  t.mock.timers.enable({ apis: ['setTimeout'] })
  for (const cancel of [touch('touchmove', 1, 99), touch('touchcancel', 0), touch('touchstart', 2),
    new win.Event('scroll'), pointer('pointercancel'), pointer('pointerdown', false)]) {
    el.dispatchEvent(touch('touchstart'))
    assert.equal(doc.body.dispatchEvent(cancel), true)
    t.mock.timers.tick(600)
    assert.equal(menus.length, 0, cancel.type)
  }
  el.dispatchEvent(touch('touchstart', 2))
  t.mock.timers.tick(600)
  assert.equal(menus.length, 0)
  el.dispatchEvent(touch('touchstart'))
  t.mock.timers.tick(500)
  assert.equal(menus.length, 1)
})

test('팀·공휴일·콜백 없는 일정은 기본 동작 유지, 누르는 중 비활성화해도 열리지 않는다', async t => {
  const original = await card()
  t.mock.timers.enable({ apis: ['setTimeout'] })
  original.dispatchEvent(pointer('pointerdown'))
  for (const item of [event, { ...event, id: 't-3-7' }, { ...event, isHoliday: true }, { ...event, calendarId: 'holiday' }]) {
    const el = await card(mobile, item, item !== event)
    assert.equal(el.hasAttribute('aria-haspopup'), false)
    assert.equal(el.dispatchEvent(context()), true)
    assert.equal(el.dispatchEvent(key('ContextMenu')), true)
    assert.equal(el.dispatchEvent(key('F10')), true)
    el.dispatchEvent(touch('touchstart'))
    t.mock.timers.tick(600)
    el.click()
  }
  assert.equal(menus.length, 0)
  assert.equal(selections.length, 4)
})
