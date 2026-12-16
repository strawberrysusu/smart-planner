import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, mock, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement as h } from 'react'
import { createServer } from 'vite'

process.env.TZ = 'Pacific/Honolulu'
const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const [week, day, month, sidebar, dock, tasks] = await Promise.all(
  ['WeekTimeGrid', 'MobileDayView', 'MonthView', 'SidebarContent', 'BottomCapacityDock', 'TasksView']
    .map(async name => (await vite.ssrLoadModule(`/src/ui/components/${name}.tsx`))[name])
)
const { calculateDaySpoons } = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
const selectedDate = '2026-12-14'
const props = {
  selectedDate, events: [], dailyCapacity: 10, selectedEventId: null,
  visibleLayers: { recovery: true, focus: true, collab: true },
}
const summary = calculateDaySpoons([], selectedDate, 10)
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  mock.timers.enable({ apis: ['Date', 'setTimeout'], now: Date.parse('2026-12-14T23:59:59.800+09:00') })
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  mock.timers.reset()
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })
const render = (...views: ReturnType<typeof h>[]) => act(async () => root.render(h('main', null, ...views)))
const line = () => doc.querySelector<HTMLElement>('[aria-label^="서울 현재 시각"]')
const current = () => [...doc.querySelectorAll('[aria-current=date]')].map(b => b.getAttribute('aria-label'))

test('서울 23:59에서 자정 경계에 주간 선과 오늘만 이동하고 선택일은 그대로다', async () => {
  await render(h(week, props))
  assert.equal(line()?.style.top, '1079px')
  assert.ok(line()?.parentElement?.querySelector('[aria-label*="14일 (월) 오후 11시"]')?.classList.contains('h-[60px]'))
  await act(async () => mock.timers.tick(199))
  assert.match(current()[0]!, /14일/)
  await act(async () => mock.timers.tick(1))
  assert.equal(line()?.style.top, '0px')
  assert.ok(line()?.parentElement?.querySelector('[aria-label*="15일 (화) 오전 12시"]'))
  assert.match(current()[0]!, /15일/)
  assert.match(doc.querySelector('[aria-pressed=true]')!.getAttribute('aria-label')!, /14일/)
  await render(h(week, { ...props, selectedDate: '2026-12-21' }))
  assert.equal(line(), null)
})

test('일간은 탭 복귀·포커스·페이지 복원·재접속 때 실제 서울 분을 읽고 날짜가 다르면 선을 숨긴다', async () => {
  await render(h(day, props))
  assert.equal(line()?.style.top, '1439px')
  for (const [i, name] of ['visibilitychange', 'focus', 'pageshow', 'online'].entries()) {
    mock.timers.setTime(Date.parse(`2026-12-14T0${i}:17:58+09:00`))
    const target = name === 'visibilitychange' ? doc : win
    await act(async () => { target.dispatchEvent(new win.Event(name)) })
    assert.equal(line()?.style.top, `${i * 60 + 17}px`)
    assert.equal(line()?.getAttribute('aria-label'), `서울 현재 시각 0${i}:17`)
  }
  await act(async () => mock.timers.tick(2000))
  assert.equal(line()?.style.top, '198px')
  mock.timers.setTime(Date.parse('2026-12-15T02:30:00+09:00'))
  await act(async () => { win.dispatchEvent(new win.Event('focus')) })
  assert.equal(line(), null)
  assert.match(current()[0]!, /15일/)
})

test('월간, 미니 달력, 할 일 마감, 하단 오늘 표시가 새로고침 없이 함께 바뀐다', async () => {
  const list = { id: '1', title: '공부', color: 'primary' }
  const task = { id: '1', title: '복습', listId: list.id, dueDate: selectedDate, subtasks: [], spoons: 1 }
  await render(h(month, props), h(sidebar, { ...props, activeSection: 'calendar', tasks: [], taskLists: [],
    categories: [], members: [], activeMembers: {}, activeCalendars: {} }),
  h(tasks, { tasks: [task], taskLists: [list], activeListFilter: 'all' }), h(dock, { ...props, summary }))
  assert.equal(current().length, 2)
  assert.ok(current().every(label => label?.includes('14일')))
  assert.match(doc.body.textContent, /오늘 · 12월 14일 \(월\)/)
  assert.match(doc.body.textContent, /D-DAY/)
  assert.match(doc.body.textContent, /12월 14일 \(월\)·/)
  assert.doesNotMatch(doc.body.textContent, /수요일/)
  await act(async () => mock.timers.tick(200))
  assert.equal(current().length, 2)
  assert.ok(current().every(label => label?.includes('15일')))
  assert.doesNotMatch(doc.body.textContent, /오늘/)
})

test('주간·일간·하단·메뉴 어디에서도 산책이나 휴식을 제안하지 않는다', async () => {
  mock.timers.setTime(Date.parse('2026-12-14T09:00:00+09:00'))
  const menu = { activeSection: 'calendar', tasks: [], taskLists: [], categories: [], members: [], activeMembers: {}, activeCalendars: {} }
  for (const date of [selectedDate, '2026-12-15']) {
    const p = { ...props, selectedDate: date }
    await render(h(week, p), h(day, p), h(sidebar, { ...p, ...menu }), h(dock, { ...p, summary }))
    assert.match(doc.body.textContent, /0 \/ 10/)
    assert.doesNotMatch(doc.body.innerHTML, /산책|휴식|회복 추가|회복 시간/)
  }
})

test('23시부터 다음 날 00시까지인 일정은 종료일에 중복되지 않는다', async () => {
  const event = { id: '1', date: selectedDate, title: '야간 복습', startTime: '23:00', endTime: '00:00', layer: 'focus', spoons: 1 }
  await render(h(day, { ...props, events: [event] }))
  const card = doc.querySelector<HTMLElement>('[role=button][title^="야간 복습"]')!
  assert.equal(card.style.top, '1380px')
  assert.equal(card.style.height, '58px')
  assert.match(card.title, /오후 11:00.*15일.*오전 12:00/)
  await render(h(day, { ...props, selectedDate: '2026-12-15', events: [event] }))
  assert.doesNotMatch(doc.body.textContent, /야간 복습/)
})

for (const [name, view] of [['주간', week], ['일간', day]] as const) {
  test(`${name} 같은 시각의 두 일정은 서로 다른 열에서 각각 원본을 열고 터치 메뉴를 유지한다`, async () => {
    const events = ['새벽 복습', '새벽 독서'].map(title => ({
      id: title, title, date: selectedDate, startTime: '00:05', endTime: '00:35', layer: 'focus', spoons: 1,
    }))
    const selected: unknown[] = []
    await render(h(view, { ...props, events, onOpenEventMenu() {},
      onSelectEvent: (event: unknown, iso: string) => selected.push([event, iso]) }))
    const cards = [...doc.querySelectorAll<HTMLElement>('[role=button][title^="새벽"]')]
    assert.equal(cards.length, 2)
    for (const [i, card] of cards.entries()) {
      const box = view === week ? card.parentElement as HTMLElement : card
      assert.equal(box.style.top, '5px')
      assert.equal(box.style.height, '28px')
      assert.equal(box.style.left, `calc(${i * 50}% + 1px)`)
      assert.equal(box.style.right, `calc(${(1 - i) * 50}% + 1px)`)
      assert.ok(card.textContent.includes(events[i].title))
      assert.equal(card.tabIndex, 0)
      assert.equal(card.getAttribute('aria-haspopup'), 'menu')
      await act(async () => { card.click() })
      assert.equal(selected.length, i + 1)
      assert.deepEqual(selected[i], [events[i], selectedDate])
    }
  })
}
