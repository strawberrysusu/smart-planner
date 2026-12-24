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
const { InspectorDrawer } = await server.ssrLoadModule('/src/ui/components/InspectorDrawer.tsx')
const { calculateDaySpoons } = await server.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await server.close(); await win.happyDOM.close() })

const ev: CalendarEvent = Object.freeze({
  id: 's-17', title: '출장', date: '2026-12-11', endDate: '2026-12-13', startTime: '22:00', endTime: '07:00',
  layer: 'focus', spoons: 4, icon: 'work', notes: '방문 일정', meetingUrl: 'https://example.test/',
})
const selectedDate = '2026-12-12'
const noop = () => {}
const more = `button[aria-label="${ev.title} 일정 더보기"]`
const render = async (props: object) => act(async () => {
  root.render(createElement(InspectorDrawer, {
    selectedDate, dayEvents: [ev], daySummary: calculateDaySpoons([ev], selectedDate, 10), dailyCapacity: 10,
    event: null, rightPanelOpen: true, onToggleRightPanel: noop, onSelectEvent: noop, onCreateOnDate: noop,
    onAddRestBuffer: noop, onEditEvent: noop, onDeleteEvent: noop, pinnedMemo: '', onSavePinnedMemo: noop,
    ...props,
  }))
})
function mobileTarget(detail: boolean) {
  const panel = doc.querySelector('[role="dialog"]')!
  const target = detail ? panel.querySelector<TestElement>('h2')
    : [...panel.querySelectorAll<TestElement>('button')].find(button => button.textContent.includes(ev.title))
  assert.ok(target)
  return target
}
const contextClick = (target: TestElement) => target.dispatchEvent(new win.MouseEvent('contextmenu', {
  bubbles: true, cancelable: true, button: 2, clientX: 128, clientY: 205,
}))

for (const detail of [false, true]) {
  const view = detail ? '원본 상세' : '중간 날짜 카드'
  test(`${view}: PC·태블릿·모바일 더보기는 버튼 위치와 같은 원본을 전달하고 선택을 바꾸지 않는다`, async t => {
    const open = t.mock.fn()
    const select = t.mock.fn()
    await render({ event: detail ? ev : null, onOpenEventMenu: open, onSelectEvent: select })
    assert.equal(doc.querySelector('button button'), null)
    const buttons = doc.querySelectorAll<TestElement>(more)
    assert.equal(buttons.length, 3)
    for (const [index, button] of buttons.entries()) {
      assert.equal(button.getAttribute('aria-haspopup'), 'menu')
      button.getBoundingClientRect = () => new win.DOMRect(230, 100 + index, 40, 40)
      await act(async () => button.click())
      const [item, x, y, trigger] = open.mock.calls[index].arguments
      assert.equal(item, ev)
      assert.deepEqual([x, y], [230, 140 + index])
      assert.equal(trigger, button)
    }
    assert.equal(open.mock.callCount(), 3)
    assert.equal(select.mock.callCount(), 0)
    if (!detail) {
      await act(async () => mobileTarget(false).click())
      assert.equal(select.mock.calls[0].arguments[0], ev)
    }
  })

  test(`${view}: 우클릭으로 원본 메뉴를 열되 회의 링크의 기본 메뉴는 가로채지 않는다`, async t => {
    const open = t.mock.fn()
    await render({ event: detail ? ev : null, onOpenEventMenu: open })
    assert.equal(contextClick(mobileTarget(detail)), false)
    if (detail) assert.equal(contextClick(doc.querySelector<TestElement>('[role="dialog"] a')!), true)
    assert.equal(open.mock.callCount(), 1)
    const [item, x, y] = open.mock.calls[0].arguments
    assert.equal(item, ev)
    assert.deepEqual([x, y], [128, 205])
  })

  test(`${view}: 길게 누른 뒤 손을 떼도 메뉴만 한 번 열고 일정 선택으로 이어지지 않는다`, async t => {
    const open = t.mock.fn()
    const select = t.mock.fn()
    await render({ event: detail ? ev : null, onOpenEventMenu: open, onSelectEvent: select })
    const target = mobileTarget(detail)
    t.mock.timers.enable({ apis: ['setTimeout'] })
    const touch = (type: string) => target.dispatchEvent(new win.PointerEvent(type, {
      bubbles: true, pointerType: 'touch', isPrimary: true, clientX: 87, clientY: 160,
    }))
    touch('pointerdown')
    t.mock.timers.tick(600)
    touch('pointerup')
    target.click()
    assert.equal(open.mock.callCount(), 1)
    const [item, x, y] = open.mock.calls[0].arguments
    assert.equal(item, ev)
    assert.deepEqual([x, y], [87, 160])
    assert.equal(select.mock.callCount(), 0)
  })

  test(`${view}: 팀·읽기 전용·공휴일과 메뉴 미연결 상태에서는 더보기와 제스처가 없다`, async t => {
    const open = t.mock.fn()
    for (const [item, readOnly, callback] of [
      [ev, true, open], [{ ...ev, id: 't-2-17' }, false, open], [{ ...ev, isHoliday: true }, false, open],
      [{ ...ev, calendarId: 'holiday' }, false, open], [{ ...ev, id: 'local-17' }, false, open],
      [{ ...ev, colorLabel: 'holiday-red', calendarId: '1' }, false, open], [ev, false, undefined],
    ] as const) {
      await render({ dayEvents: [item], event: detail ? item : null, readOnly, onOpenEventMenu: callback })
      assert.equal(doc.querySelector(more), null)
      assert.equal(contextClick(mobileTarget(detail)), true)
    }
    assert.equal(open.mock.callCount(), 0)
  })
}

test('접힌 사이드바도 원본 일정의 빠른 메뉴를 열고, 모바일 시트는 위에 열린 메뉴를 가두지 않는다', async t => {
  const open = t.mock.fn()
  await render({ rightPanelOpen: false, onOpenEventMenu: open })
  const icon = doc.querySelector<TestElement>('button[aria-label="출장 상세 보기"]')!
  assert.equal(contextClick(icon), false)
  assert.equal(open.mock.calls[0].arguments[0], ev)
  for (const overlayOpen of [false, true, false]) {
    await render({ overlayOpen, onOpenEventMenu: open })
    assert.equal(doc.querySelector('[role="dialog"]')!.getAttribute('aria-modal'), String(!overlayOpen))
  }
})

test('월간 달력은 그날 마감인 할 일을 모두 체크줄로, 날짜 패널도 그날 마감인 할 일을 보여 주고 팀 화면에서는 숨긴다', async () => {
  const { MonthView } = await server.ssrLoadModule('/src/ui/components/MonthView.tsx')
  const task = { id: 'rest', dueDate: selectedDate, title: '산책 · 20분', layer: 'recovery', spoons: -1.5, completed: false }
  const opened: unknown[] = []
  const props = {
    selectedDate, events: [], dayEvents: [], dailyCapacity: 10,
    tasks: [task, { ...task, id: 'done', title: '완료한 휴식', completed: true },
      { ...task, id: 'old', title: '보관한 휴식', archivedAt: 1 }, { ...task, id: 'study', title: '과제 제출', layer: 'focus' }],
    onEditTask: (value: unknown) => opened.push(value),
  }
  const month = async (team = false) => act(async () => {
    root.render(createElement(MonthView, { ...props, teamMembers: team ? [] : undefined }))
  })
  await month()
  const chip = doc.querySelector<TestElement>(`[data-restore-date="${selectedDate}"] button[title="${task.title}"]`)!
  await act(async () => chip.click())
  assert.match(doc.body.textContent, /과제 제출/)
  assert.match(doc.body.textContent, /완료한 휴식/)
  assert.doesNotMatch(doc.body.textContent, /보관한 휴식/)
  await render(props)
  assert.doesNotMatch(doc.body.textContent, /예정된 일정이 없습니다|보관한 휴식/)
  assert.match(doc.body.textContent, /과제 제출/)
  assert.match(doc.body.textContent, /완료한 휴식/)
  const row = [...doc.querySelectorAll('button')].find(button => button.textContent.includes(task.title))!
  await act(async () => row.click())
  assert.deepEqual(opened, [task, task])
  await render({ ...props, readOnly: true })
  assert.ok(!doc.body.textContent.includes(task.title))
  await month(true)
  assert.ok(!doc.body.textContent.includes(task.title))
})

test('모바일 팀 메모는 공유 대상을 표시하고 접었다 펴도 같은 초안을 저장한다', async t => {
  const save = t.mock.fn()
  const teamMemo = { text: '팀 초안', phase: 'ready', dirty: true, disabled: false, save }
  await render({ isDesktop: false, readOnly: true, pinnedMemo: teamMemo.text, teamMemo })
  const panel = doc.querySelector('[role="dialog"]')!
  const toggle = panel.querySelector<TestElement>('button[aria-controls$="-memo"]')!
  assert.ok(toggle.textContent.includes('팀 고정 메모'))
  assert.ok(panel.textContent.includes('저장하면 팀원 전체에게 공개돼요.'))
  assert.ok(!panel.textContent.includes('내 계정 · 이 기기'))
  await act(async () => toggle.click())
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  await act(async () => toggle.click())
  assert.equal(panel.querySelector('textarea')!.value, teamMemo.text)
  const submit = [...panel.querySelectorAll<TestElement>('button')].find(el => el.textContent === '저장')!
  await act(async () => submit.click())
  assert.equal(save.mock.callCount(), 1)
})

test('날짜 패널의 할 일 체크는 완료를 바꾸고, 제목은 편집 창을 연다', async () => {
  const task = { id: 'due', dueDate: selectedDate, title: '보고서 제출', layer: 'focus', spoons: 2, completed: false }
  const toggled: string[] = []; const opened: unknown[] = []
  await render({ tasks: [task], onEditTask: (t: unknown) => opened.push(t), onToggleTask: (id: string) => toggled.push(id) })
  const row = doc.querySelector<TestElement>('.day-task')!
  assert.equal(row.querySelector('[role="checkbox"]')!.getAttribute('aria-checked'), 'false')
  await act(async () => row.querySelector<TestElement>('[role="checkbox"]')!.click())
  await act(async () => [...row.querySelectorAll<TestElement>('button')].find(b => b.textContent.includes('보고서 제출'))!.click())
  assert.deepEqual(toggled, ['due'])
  assert.deepEqual(opened, [task])
})
