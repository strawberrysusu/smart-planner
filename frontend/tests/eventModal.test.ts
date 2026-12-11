import assert from 'node:assert/strict'
import { beforeEach, afterEach, after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLInputElement, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
let root: ReturnType<typeof createRoot>
let closed: number
let saved: { data: Omit<CalendarEvent, 'id'>; id?: string }[]
let reply: () => boolean | void | Promise<boolean | void>
const initial: CalendarEvent = { id: 's-7', date: '2026-12-31', startTime: '22:00', endTime: '06:30', title: '야간',
  calendarId: 'work', layer: 'focus', spoons: 1, icon: 'event', notes: '원본 메모', members: ['one'], privateToMe: true, remindMinutes: 15 }
function render(initialEvent: CalendarEvent | null = null, isOpen = true) {
  return act(async () => root.render(createElement(EventModal, { isOpen, initialEvent, defaultDate: '2028-01-01', defaultTitle: '시험',
    categories: [{ id: 'work', label: '업무', layer: 'focus', colorLabel: 'teal-label', swatchClass: '', checkClass: '', icon: 'work' }],
    onClose: () => { closed++ }, onSave: (data: Omit<CalendarEvent, 'id'>, id?: string) => { saved.push({ data, id }); return reply() },
  })))
}
function inputs(type: string) { return [...doc.querySelectorAll<HTMLInputElement>(`input[type=${type}]`)] }
function dates() { return inputs('date').map(n => n.value) }
function times() { return inputs('time').map(n => n.value) }
function edit(type: string, index: number, value: string) {
  return act(async () => {
    const n = inputs(type)[index]
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(n, value)
    n.dispatchEvent(new win.Event('input', { bubbles: true }))
    n.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
}
function send() { doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) }
async function checkBlocked(message: RegExp) {
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', message)
  assert.equal(doc.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled, true)
  const count = saved.length
  await act(async () => send())
  assert.equal(saved.length, count, 'Enter나 프로그램 제출도 저장을 건너뛴다')
}
beforeEach(() => {
  closed = 0; saved = []; reply = () => true
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })

test('새 일정의 종료 날짜는 같은 날로 따라가지만, 사용자가 잡은 여러 날 범위를 덮어쓰지 않는다', async () => {
  await render()
  assert.deepEqual(dates(), ['2028-01-01', '2028-01-01'])
  assert.deepEqual(times(), ['10:00', '11:00'])
  await edit('date', 0, '2028-02-28')
  assert.deepEqual(dates(), ['2028-02-28', '2028-02-28'])
  await edit('date', 1, '2028-03-02'); await edit('date', 0, '2028-02-29')
  await render() // 부모가 바빠지거나 날짜 라벨을 새 배열로 받아도 기간은 그대로
  assert.deepEqual(dates(), ['2028-02-29', '2028-03-02'])
  assert.match(doc.body.textContent, /2028-02-29 10:00 ~ 2028-03-02 11:00/)
  await act(async () => send()); assert.equal(closed, 1)
  assert.deepEqual([saved[0].data.date, saved[0].data.endDate], dates())
})

test('거꾸로 된 날짜는 저장할 수 없고 윤년 366일은 가능하지만 367일은 안 된다', async () => {
  await render(); await edit('date', 1, '2027-12-31'); await checkBlocked(/종료 날짜.*이후/)
  await edit('date', 1, '2029-01-01'); await checkBlocked(/366일/)
  await edit('date', 1, '2028-12-31')
  assert.equal(doc.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled, false)
  await act(async () => send()); assert.equal(saved.length, 1)
})

test('여러 날 시간 지정에는 끝 시각이 필요하지만 종일은 두 날짜와 sentinel을 저장한다', async () => {
  await render(); await edit('date', 1, '2028-01-04'); await edit('time', 1, '')
  await checkBlocked(/종료 시각이 필요/)
  await act(async () => doc.querySelector<HTMLButtonElement>('button[role=switch]')!.click())
  assert.deepEqual(times(), []); assert.deepEqual(dates(), ['2028-01-01', '2028-01-04'])
  assert.match(doc.body.textContent, /2028-01-01 ~ 2028-01-04 · 종일/)
  await act(async () => send())
  const e = saved[0].data
  assert.deepEqual([e.date, e.endDate, e.startTime, e.endTime, e.isAllDay, e.spoons], ['2028-01-01', '2028-01-04', '00:00', '23:59', true, 0])
})

test('같은 날 같은/이른 끝 시각은 안 되며, 끝 없는 한 시각 일정은 표시용 끝을 저장하지 않는다', async () => {
  await render({ ...initial, endDate: null, sourceEndTime: null, startTime: '23:58', endTime: '23:55' })
  assert.deepEqual(dates(), ['2026-12-31', '2026-12-31']); assert.deepEqual(times(), ['23:58', ''])
  await edit('time', 1, '23:58'); await checkBlocked(/늦어야/)
  await edit('time', 1, '09:00'); await checkBlocked(/늦어야/)
  await edit('time', 1, ''); await act(async () => send())
  assert.equal(saved[0].data.endTime, ''); assert.equal(saved[0].data.endDate, initial.date)
})

test('연말 야간 일정은 다음 날로 열리고, 명시적 종료 날짜가 있으면 원래 범위가 우선한다', async () => {
  await render(initial)
  assert.deepEqual(dates(), ['2026-12-31', '2027-01-01']); assert.deepEqual(times(), ['22:00', '06:30'])
  await act(async () => send()); assert.equal(saved[0].data.endDate, '2027-01-01')
  await render(null, false); await render({ ...initial, endDate: '2027-01-03' })
  await edit('text', 0, '새 제목'); await act(async () => send())
  const { data, id } = saved[1]
  assert.deepEqual([id, data.title, data.date, data.endDate, data.startTime, data.endTime, data.notes, data.privateToMe, data.remindMinutes, data.members],
    ['s-7', '새 제목', '2026-12-31', '2027-01-03', '22:00', '06:30', '원본 메모', true, 15, ['one']])
})

test('저장 중에는 닫기와 중복 요청을 막고 false/예외 후에도 입력과 재시도를 보존한다', async () => {
  let resolve!: (ok: boolean) => void
  reply = () => new Promise(done => { resolve = done })
  await render(); await edit('text', 0, '유지할 제목'); await edit('date', 1, '2028-01-08')
  await act(async () => { send(); send() })
  assert.equal(saved.length, 1); assert.equal(doc.querySelector('fieldset')!.disabled, true)
  await act(async () => { doc.querySelector<HTMLButtonElement>('button[aria-label=닫기]')!.click(); (doc.querySelector('[role=dialog]')!.parentElement as HTMLElement).click() })
  assert.equal(closed, 0)
  await render(); await act(async () => resolve(false))
  assert.equal(closed, 0); assert.equal(inputs('text')[0].value, '유지할 제목'); assert.equal(dates()[1], '2028-01-08')
  assert.match(doc.querySelector('[role=alert]')!.textContent, /다시 시도/)
  reply = async () => { throw new Error('offline') }; await act(async () => send()); assert.equal(closed, 0)
  reply = () => undefined; await act(async () => send()); assert.equal(closed, 1)
  assert.deepEqual(saved[0].data, saved[2].data)
})

test('강제로 닫고 다시 연 뒤에는 이전 요청이 새 초안을 닫지 않는다', async () => {
  let resolve!: (ok: boolean) => void
  reply = () => new Promise(done => { resolve = done })
  await render(initial); await act(async () => send())
  await render(null, false); await render(); await edit('text', 0, '새 초안')
  await act(async () => resolve(true))
  assert.equal(closed, 0); assert.equal(inputs('text')[0].value, '새 초안')
})

test('기존 하루 종일 일정을 시간으로 바꿔도 날짜는 같고 다시 종일로 바꾸면 sentinel이 유지된다', async () => {
  await render({ ...initial, startTime: '00:00', endTime: '23:59', isAllDay: true })
  const toggle = () => act(async () => doc.querySelector<HTMLButtonElement>('button[role=switch]')!.click())
  assert.deepEqual(dates(), ['2026-12-31', '2026-12-31']); assert.deepEqual(times(), [])
  await toggle(); assert.deepEqual(times(), ['10:00', '11:00'])
  await toggle(); await act(async () => send())
  assert.deepEqual([saved[0].data.isAllDay, saved[0].data.startTime, saved[0].data.endTime], [true, '00:00', '23:59'])
})

test('내용을 바꾸지 않았으면 바로 닫고, 바꾼 내용은 폐기에 동의한 경우에만 닫는다', async () => {
  let allow = false; let prompts = 0
  Object.assign(win, { confirm: () => { prompts++; return allow } })
  try {
    const close = () => act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label=닫기]')!.click())
    await render(); await close(); assert.equal(closed, 1); assert.equal(prompts, 0)
    await edit('date', 1, '2028-01-02'); await close(); assert.equal(closed, 1); assert.equal(prompts, 1)
    assert.equal(dates()[1], '2028-01-02')
    allow = true; await close(); assert.equal(closed, 2); assert.equal(prompts, 2)
  } finally { Reflect.deleteProperty(win, 'confirm') }
})
