import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLSelectElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null, ws: false } })
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
const originalFetch = globalThis.fetch
const date = '2026-12-31'
const event = { id: 's-1', title: '야간', date, startTime: '10:00', endTime: '11:00' }
let root: ReturnType<typeof createRoot>
let changes: string[]
let closed: number
let singles: number
beforeEach(() => {
  changes = []; closed = 0; singles = 0
  setCurrentUserId(10)
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  setCurrentUserId(null)
})
after(async () => { await vite.close(); await win.happyDOM.close() })
function render(props = {}) {
  return act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent: null, defaultDate: date, defaultTitle: '시험',
    categories: [{ id: '3', label: '오전' }, { id: '-1', label: '기타' }],
    onSave: () => { singles++ }, onClose: () => { closed++ },
    onBatchChanged: (message: string) => changes.push(message), ...props,
  })))
}
function click(selector: string) { return act(async () => doc.querySelector<HTMLElement>(selector)!.click()) }
function submit() {
  return act(async () => {
    doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true }))
  })
}
const toggle = '.batch-toggle input'

test('수정·복사·기간·반복 일정은 일괄 등록 불가', async () => {
  await render({ initialEvent: event }); assert.equal(doc.querySelector(toggle), null)
  await render({ duplicateFrom: event }); assert.equal(doc.querySelector(toggle), null)
  await render()
  const end = doc.querySelectorAll('input[type=date]')[1]
  for (const value of ['2027-01-01', date]) {
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(end, value)
      end.dispatchEvent(new win.Event('change', { bubbles: true }))
    })
    assert.equal(Boolean(doc.querySelector(toggle)), value === date)
  }
  await act(async () => {
    const repeat = doc.querySelector<HTMLSelectElement>('select[aria-label="반복"]')!
    repeat.value = 'DAILY'; repeat.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(doc.querySelector(toggle), null)
})

test('연말 종일 일괄 등록에서 실패한 날짜만 남기고 같은 요청 번호로 재시도', async () => {
  const bodies: { date: string; endDate: string; requestId: string; startTime: string; endTime: string; allDay: boolean }[] = []
  globalThis.fetch = async (_, init) => {
    const body = JSON.parse(String(init?.body)); bodies.push(body)
    return bodies.length === 2 ? Response.json({ message: '충돌' }, { status: 409 }) : Response.json({ ...body, id: bodies.length, revision: 0 })
  }
  await render(); await click(toggle); await click('[aria-label="일괄 등록 다음 달"]')
  await click('.batch-grid button'); await click('button[role=switch]')
  assert.equal(doc.querySelector('input[type=date], select[aria-label="반복"]'), null)
  assert.match(doc.body.textContent, /선택한 2일에 일정 등록/)
  await submit()
  assert.equal(closed, 0); assert.deepEqual(changes, [''])
  assert.match(doc.body.textContent, /미완료 1일/)
  assert.equal(doc.querySelector('.batch-list button')!.getAttribute('aria-label'), '2027-01-01 선택 해제')
  await submit()
  assert.deepEqual(bodies.map(b => b.date), [date, '2027-01-01', '2027-01-01'])
  assert.ok(bodies.every(b => b.date === b.endDate && b.allDay === true && b.startTime === '00:00' && b.endTime === '23:59'))
  assert.equal(bodies[1].requestId, bodies[2].requestId)
  assert.equal(singles, 0); assert.equal(closed, 1); assert.match(changes[1], /등록을 완료/)
})

test('제목 없이 근무 라벨만 등록하며 기타 교체 시 현재 판 번호를 전달', async () => {
  const writes: unknown[] = []
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') return Response.json({ month: '2026-12', labels: [{ id: 3 }],
      dayLabels: [{ date, labelId: -1, customRevision: 'rev' }] })
    writes.push([url, init?.method, JSON.parse(String(init?.body))])
    return Response.json({ date, labelId: 3 })
  }
  await render({ defaultTitle: '' }); await click(toggle); await click('.batch-mode button:last-child')
  assert.equal(doc.querySelector('#event-title'), null)
  assert.equal(doc.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled, false)
  await submit()
  const dialog = doc.querySelector<HTMLElement>('[role=alertdialog]')!
  assert.ok(dialog)
  assert.match(dialog.textContent!, /기존 근무 라벨을 교체/)
  assert.deepEqual(writes, [])
  await click('[role=alertdialog] button[data-action="confirm"]')
  assert.deepEqual(writes, [[`/api/day-labels/${date}`, 'PUT', { labelId: 3, previousLabelId: -1, previousCustomRevision: 'rev' }]])
  assert.equal(singles, 0); assert.equal(closed, 1)
})

async function selectTwoDates() {
  await render(); await click(toggle); await click('[aria-label="일괄 등록 다음 달"]')
  await click('.batch-grid button'); await click('button[role=switch]')
}

test('부분 성공 후 창을 닫고 삭제한 두 날짜를 다시 등록하면 둘 다 새 번호로 저장', async () => {
  const sent: { date: string; requestId: string }[] = []
  globalThis.fetch = async (_, init) => {
    const body = JSON.parse(String(init?.body)); sent.push(body)
    return sent.length === 1 ? Response.json({ code: 'DUPLICATE_SCHEDULE' }, { status: 409 })
      : Response.json({ ...body, id: sent.length, revision: 0 }, { status: 201 })
  }
  await selectTwoDates(); await submit()
  await render({ isOpen: false })
  await selectTwoDates(); await submit()
  assert.deepEqual(sent.map(item => item.date), [date, '2027-01-01', date, '2027-01-01'])
  assert.equal(new Set(sent.map(item => item.requestId)).size, 4)
  assert.match(changes[1], /2일에 일정 등록을 완료/)
  assert.equal(closed, 1)
})

test('전체 중복 충돌은 달력 갱신을 한 번 요청하고 통신 실패는 갱신하지 않는다', async () => {
  globalThis.fetch = async () => Response.json({ code: 'DUPLICATE_SCHEDULE', message: '중복' }, { status: 409 })
  await selectTwoDates(); await submit()
  assert.deepEqual(changes, [''])
  assert.match(doc.body.textContent, /중복.*미완료 2일/)
  globalThis.fetch = async () => { throw new Error('offline') }
  await submit()
  assert.deepEqual(changes, [''])
  assert.match(doc.body.textContent, /연결.*미완료 2일/)
  assert.equal(closed, 0)
})

test('별표를 켠 등록이 중간에 끊겨도 다시 시도할 때 같은 내용과 번호를 보낸다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-29T14:00:00+09:00') })
  const sent: { date: string; requestId: string; remindMinutes: number | null }[] = []
  let cut = true
  globalThis.fetch = async (_, init) => {
    const body = JSON.parse(String(init?.body)); sent.push(body)
    // 둘째 날짜는 서버에 저장됐지만 답을 받지 못했다.
    if (cut && sent.length === 2) throw new Error('offline')
    return Response.json({ ...body, id: sent.length, revision: 0 })
  }
  const pick = (day: number) => click(`.batch-grid button[aria-label*="12월 ${day}일"]`)
  await render({ defaultDate: '2026-12-29', defaultStartHour: 10 })
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent.includes('중요 일정'))!.click())
  await click(toggle); await pick(30); await submit()
  assert.match(doc.body.textContent, /미완료 1일/)
  cut = false
  await pick(31); await submit()
  assert.deepEqual(sent.map(item => [item.date.slice(-2), item.remindMinutes]), [['29', null], ['30', null], ['30', null], ['31', null]])
  assert.equal(sent[1].requestId, sent[2].requestId)
  assert.equal(closed, 1)
})

test('여러 날짜 등록 달력의 주말 색은 열 위치가 아니라 요일과 토요일 색 설정을 따른다', async () => {
  await render()
  await click(toggle)
  const tones = () => [...doc.querySelectorAll<HTMLElement>('.batch-grid > span[aria-hidden]')].map(day => [day.textContent, day.dataset.tone])
  try {
    assert.deepEqual(tones().filter(([, tone]) => tone), [['일', 'red'], ['토', 'red']])
    await act(async () => { updatePreference('weekStartsOn', 'monday'); updatePreference('saturdayBlue', true) })
    assert.deepEqual(tones()[0], ['월', undefined])
    assert.deepEqual(tones().slice(5), [['토', 'blue'], ['일', 'red']])
    assert.equal(doc.querySelector<HTMLElement>('.batch-grid button[aria-label*="12월 27일"]')!.dataset.tone, 'red')
  } finally {
    await act(async () => { updatePreference('weekStartsOn', 'sunday'); updatePreference('saturdayBlue', false) })
  }
})
