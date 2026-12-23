import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, mock, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement as h } from 'react'
import { createServer } from 'vite'

process.env.TZ = 'Pacific/Honolulu'
const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const [week, day, month, sidebar, tasks] = await Promise.all(
  ['WeekTimeGrid', 'MobileDayView', 'MonthView', 'SidebarContent', 'TasksView']
    .map(async name => (await vite.ssrLoadModule(`/src/ui/components/${name}.tsx`))[name])
)
const { PlannerDesktopSidebar } = await vite.ssrLoadModule('/src/PlannerSidebar.tsx')
const selectedDate = '2026-12-14'
const props = {
  selectedDate, events: [], dailyCapacity: 10, selectedEventId: null, walkAdded: false,
  visibleLayers: { recovery: true, focus: true, collab: true },
}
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
const walk = () => doc.querySelector<HTMLElement>('button[title^="추천: 20분 산책"]')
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
  assert.deepEqual(current(), [])
  assert.match(doc.querySelector('[aria-pressed=true]')!.getAttribute('aria-label')!, /14일/)
})

test('월간, 미니 달력, 할 일 마감이 새로고침 없이 함께 바뀐다', async () => {
  const list = { id: '1', title: '공부', color: 'primary' }
  const task = { id: '1', title: '복습', listId: list.id, dueDate: selectedDate, subtasks: [], spoons: 1 }
  await render(h(month, props), h(sidebar, { ...props, activeSection: 'calendar', tasks: [], taskLists: [],
    categories: [], members: [], activeMembers: {}, activeCalendars: {} }),
  h(tasks, { tasks: [task], taskLists: [list], activeListFilter: 'all' }))
  assert.equal(current().length, 2)
  assert.ok(current().every(label => label?.includes('14일')))
  assert.match(doc.body.textContent, /D-DAY/)
  assert.match(doc.body.textContent, /12월 14일 \(월\)·/)
  assert.doesNotMatch(doc.body.textContent, /수요일/)
  await act(async () => mock.timers.tick(200))
  assert.equal(current().length, 2)
  assert.ok(current().every(label => label?.includes('15일')))
})

test('산책은 선택한 날 15:30에만 제안하고 시간 경과, 겹침, 추가 완료, 회복 숨김을 반영한다', async () => {
  mock.timers.setTime(Date.parse('2026-12-14T15:29:59+09:00'))
  let accepted = 0
  const p = { ...props, onAcceptSuggestedWalk: () => { accepted++ } }
  await render(h(week, p))
  assert.match(walk()!.title, /14일 \(월\)/)
  assert.equal((walk()!.parentElement as HTMLElement).style.top, '570px')
  await act(async () => { walk()!.click() })
  assert.equal(accepted, 1)
  await act(async () => mock.timers.tick(1000))
  assert.equal(walk(), null)
  const tomorrow = { ...p, selectedDate: '2026-12-15' }
  await render(h(week, tomorrow))
  assert.ok(walk()!.parentElement?.parentElement?.querySelector('[aria-label*="15일 (화)"]'))
  await render(h(day, tomorrow))
  assert.equal(walk()!.style.top, '930px')
  const event = { id: '1', date: tomorrow.selectedDate, title: '면담', startTime: '15:20', endTime: '15:40', layer: 'focus', spoons: 1 }
  for (const changes of [{ events: [event] }, { walkAdded: true }, { visibleLayers: { ...props.visibleLayers, recovery: false } }]) {
    await render(h(week, { ...tomorrow, ...changes }), h(day, { ...tomorrow, ...changes }))
    assert.equal(walk(), null)
  }
})

test('다른 시간대의 산책은 낮에 드는 경우만 바뀐 시각으로 제안한다', async () => {
  const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  const suggested = () => doc.querySelectorAll<HTMLElement>('button[title*="20분 리프레시 산책"]')
  const summer = { ...props, selectedDate: '2027-06-15' }
  try {
    for (const zone of ['America/Los_Angeles', 'America/New_York']) {
      await act(async () => updatePreference('timeZone', zone))
      await render(h(week, summer), h(day, summer))
      assert.equal(suggested().length, 0, zone)
    }
    await act(async () => updatePreference('timeZone', 'Europe/London'))
    await render(h(week, summer), h(day, summer))
    assert.equal(suggested().length, 2)
    for (const chip of suggested()) assert.match(chip.title, /^오전 7:30 – 오전 7:50/)
    assert.doesNotMatch(doc.body.textContent, /오후 3:30/)
    await render(h(week, props), h(day, props))
    assert.equal(suggested().length, 0, '런던 겨울에는 06:30이라 권하지 않는다')
  } finally {
    await act(async () => updatePreference('timeZone', 'Asia/Seoul'))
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

test('산책이 있는 날에도 왼쪽 메뉴의 회복 미션 버튼을 열 수 있다', async () => {
  let opened = false
  const tomorrow = { ...props, selectedDate: '2026-12-15', walkAdded: true }
  const sidebarOptions = {
    activeSection: 'calendar', selectedDate: tomorrow.selectedDate, activeCalendars: {}, onToggleCalendar() {},
    activeMembers: {}, onToggleMember() {}, onResetMembers() {}, tasks: [], taskLists: [],
    activeListFilter: 'all', onChangeListFilter() {}, showHolidays: true, onToggleHolidays() {},
    onHome() {}, onSelectDate() {}, events: [], onSelectEvent() {}, onCreateEvent() {}, onCreateTask() {}, onSelectTask() {},
  }
  await render(h(PlannerDesktopSidebar, {
    activeSection: 'calendar', sidebarPinned: false, activeCalendars: {}, categories: [], activeListFilter: 'all',
    onChangeListFilter() {}, onToggleCalendar() {}, onOpenCreate() {}, onOpenSearch() {}, onOpenRecovery() { opened = true },
    sidebarOptions, onHome() {}, onSelectDate() {}, events: [], onSelectEvent() {}, onCreateEvent() {}, onCreateTask() {},
    onSelectTask() {}, teamName: null, onChangeScope() {}, onOpenPanel() {},
  }))
  assert.equal(doc.querySelector('.planner-sidebar-content article'), null)
  doc.querySelector<HTMLElement>('button[aria-label="회복 미션"]')!.click()
  assert.ok(opened)
  assert.doesNotMatch(doc.body.textContent, /산책 일정 추가|산책을 추가해 볼까요/)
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

test('회복 미션은 연속 중복 없이 돌고 저장 실패 시 같은 점수로 재시도한다', async t => {
  t.mock.method(crypto, 'getRandomValues', () => new Uint8Array([0]))
  const { default: RecoveryMission } = await vite.ssrLoadModule('/src/RecoveryMission.tsx')
  const saved: number[] = []
  let closed = false
  await render(h(RecoveryMission, { date: selectedDate, onDone: () => { closed = true },
    onAdd: async (_title: string, score: number) => { saved.push(score); return saved.length > 1 } }))
  const click = async (label: string) => {
    const button = [...doc.querySelectorAll('button')].find(el => el.textContent === label)!
    await act(async () => button.click())
    await act(async () => mock.timers.tick(1600))
  }
  await click('돌리기')
  const first = doc.querySelector('strong')!.textContent
  await click('다시 돌리기')
  assert.notEqual(doc.querySelector('strong')!.textContent, first)
  assert.equal(saved.length, 0)
  await click('할 일 추가')
  assert.ok(!closed && saved[0] < 0)
  assert.ok(doc.body.textContent.includes(saved[0] + ' 점'))
  await click('할 일 추가')
  assert.ok(closed)
  assert.equal(saved[0], saved[1])
})

test('회복 미션은 두 와일드카드를 유지하고 딜러의 선택에서 고른 활동만 저장한다', async t => {
  const draws = [4, 4, 9, 0, 0]
  t.mock.method(crypto, 'getRandomValues', () => new Uint8Array([draws.shift()!]))
  const { default: RecoveryMission } = await vite.ssrLoadModule('/src/RecoveryMission.tsx')
  const saved: unknown[] = []
  await render(h(RecoveryMission, { date: selectedDate,
    onAdd: async (...args: unknown[]) => { saved.push(args); return true } }))
  const sector = (icon: string) => [...doc.querySelectorAll<HTMLElement>('.material-symbols-outlined')]
    .find(el => el.textContent === icon)!.parentElement!
  const rotation = (el: typeof doc.body.parentElement) => Number(el!.getAttribute('style')!.match(/rotate\((-?[0-9.]+)deg\)/)![1])
  const nothing = sector('do_not_disturb_on')
  assert.equal(Math.abs(rotation(nothing) - rotation(sector('style'))), 180)
  const tick = () => act(async () => mock.timers.tick(1600))
  const spin = async () => {
    const button = [...doc.querySelectorAll('button')].find(el => el.textContent.endsWith('돌리기'))!
    await act(async () => button.click())
    await tick()
  }
  for (let i = 0; i < 2; i++) {
    await spin()
    assert.equal((rotation(nothing.parentElement!) + rotation(nothing)) % 360, 0)
    assert.match(doc.body.textContent, /휴대폰을 뒤집어 놓고 15분/)
    assert.match(doc.body.textContent, /-1 점/)
  }
  await spin()
  assert.match(doc.body.textContent, /딜러의 선택/)
  await tick()
  await tick()
  const options = doc.querySelectorAll<HTMLElement>('button[aria-pressed]')
  assert.equal(options.length, 2)
  assert.match(doc.querySelector('.rw-headline')!.textContent, /당첨 딜러의 선택/)
  assert.notEqual(options[0].textContent, options[1].textContent)
  assert.doesNotMatch(doc.body.textContent, /할 일 추가/)
  await act(async () => options[1].click())
  assert.deepEqual(saved, [])
  await act(async () => [...doc.querySelectorAll('button')].find(el => el.textContent === '할 일 추가')!.click())
  assert.deepEqual(saved, [['생각을 종이에 쏟아내기 · 10분', -0.5]])
})

test('회복 미션 목록에 새 미션을 아이콘 없이 더하고 지울 수 있다', async () => {
  const { default: RecoveryMission } = await vite.ssrLoadModule('/src/RecoveryMission.tsx')
  const changes: { id: string; title: string; minutes: number; spoons: number }[][] = []
  await render(h(RecoveryMission, {
    date: selectedDate, onAdd: async () => true,
    onRecoveryMissionsChange: (missions: { id: string; title: string; minutes: number; spoons: number }[]) => { changes.push(missions) },
  }))
  const box = doc.querySelector<HTMLInputElement>('input[aria-label="새 회복 미션"]')!
  assert.deepEqual(
    [...doc.querySelectorAll('.rw-recovery-options .rw-name')].slice(0, 3).map(el => el.textContent),
    ['친구에게 음성 메시지 보내기', '생각을 종이에 쏟아내기', '다섯 곡 플레이리스트 만들기'],
  )
  const setValue = Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!
  await act(async () => {
    setValue.call(box, '물 마시기')
    box.dispatchEvent(new win.InputEvent('input', { bubbles: true, inputType: 'insertText' }))
  })
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')]
    .find(button => button.textContent === '추가')!.click())
  const row = [...doc.querySelectorAll('.rw-recovery-options li')]
    .find(item => item.textContent?.includes('물 마시기'))!
  assert.ok(row)
  assert.equal(row.querySelector('.rw-recovery-option-icon'), null)
  assert.match(row.textContent!, /15분 · -1 점/)
  assert.equal(doc.querySelector('.rw-recovery-caption')?.textContent, '물 마시기')
  assert.deepEqual(changes[0].map(({ title, minutes, spoons }) => [title, minutes, spoons]), [['물 마시기', 15, -1]])
  await act(async () => row.querySelector<HTMLButtonElement>('button[aria-label="물 마시기 지우기"]')!.click())
  assert.equal([...doc.querySelectorAll('.rw-recovery-options .rw-name')].some(el => el.textContent === '물 마시기'), false)
  assert.equal(doc.querySelector('.rw-recovery-caption'), null)
  assert.deepEqual(changes[1], [])
})

test('모바일 동작 줄이기에서도 회복 미션은 추첨 후에만 결과를 표시한다', async t => {
  const { default: RecoveryMission } = await vite.ssrLoadModule('/src/RecoveryMission.tsx')
  t.mock.method(crypto, 'getRandomValues', () => new Uint8Array([0]))
  t.mock.method(win, 'matchMedia', () => ({ matches: true }))
  await render(h(RecoveryMission, { date: selectedDate, onAdd: async () => true }))
  const spin = [...doc.querySelectorAll('button')].find(el => el.textContent === '돌리기')!
  await act(async () => spin.click())
  assert.ok(spin.disabled)
  const headline = () => doc.querySelector('.rw-headline')!.textContent ?? ''
  assert.match(headline(), /고르는 중/)
  assert.doesNotMatch(headline(), /음성 메시지/)
  assert.equal([...doc.querySelectorAll('button')].some(el => el.textContent === '할 일 추가'), false)
  await act(async () => mock.timers.tick(500))
  assert.match(headline(), /음성 메시지/)
  assert.equal(spin.disabled, false)
})
