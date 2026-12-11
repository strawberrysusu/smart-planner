import assert from 'node:assert/strict'
import { test } from 'node:test'
import { act, createElement } from 'react'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
import { addDays, inMonthView, schedulesOn, showsOn, timeRange, todayKey } from '../src/dates.ts'
import { clearedAfterAdd, EMPTY_ADD_FORM, readAddDraft } from '../src/addForm.ts'
import { pendingRequest } from '../src/requestIds.ts'

test('월·해를 건너는 중간/마지막 날짜에 같은 원본 한 건을 표시한다', () => {
  const range = { id: 1, date: '2026-12-30', endDate: '2027-02-01', startTime: '22:00', endTime: '07:00' }
  for (const day of ['2026-12-30', '2027-01-17', '2027-02-01']) {
    const entries = schedulesOn([range], day)
    assert.equal(entries.length, 1)
    assert.equal(entries[0].schedule, range)
    assert.equal(entries[0].continued, day !== range.date)
  }
  assert.equal(timeRange(range), '2026-12-30 22:00 ~ 2027-02-01 07:00')
  assert.equal(inMonthView(range, '2027-01'), true)
  assert.equal(inMonthView(range, '2027-03'), false)
  assert.equal(showsOn(range, '2027-02-02'), false)
  const midnight = { ...range, endTime: '00:00' }
  assert.equal(showsOn(midnight, '2027-01-31'), true)
  assert.equal(showsOn(midnight, '2027-02-01'), false)
  assert.equal(inMonthView(midnight, '2027-02'), false)
  assert.equal(showsOn({ ...range, startTime: '00:00', endTime: '23:59' }, '2027-02-01'), true)
})

test('종료일 없는 옛 초안과 기간 초안 모두 재전송 번호를 유지한다', () => {
  for (const values of [EMPTY_ADD_FORM, { ...EMPTY_ADD_FORM, endDate: '2027-02-01' }]) {
    const sent = { ...values, date: '2027-01-28' }
    const pending = { requestId: 'saved-id', sent }
    const restored = readAddDraft(JSON.parse(JSON.stringify({ values, pending })))
    assert.deepEqual(restored.values, values)
    assert.equal(pendingRequest(restored.pending, { ...restored.values, date: sent.date }).requestId, 'saved-id')
    assert.notEqual(pendingRequest(restored.pending, { ...restored.values, endDate: '2027-02-02', date: sent.date }).requestId, 'saved-id')
    assert.equal(clearedAfterAdd(restored.values).endDate, undefined)
  }
})

test('레거시 달력의 중간 날짜에서 고치기·저장해도 원래 양끝 날짜·시각·판 번호가 그대로 간다', async () => {
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
  const { default: CalendarPage } = await server.ssrLoadModule('/src/CalendarPage.tsx')
  const doc = win.document
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  const today = todayKey()
  const range = { id: 9, date: addDays(today, -40), endDate: addDays(today, 40), startTime: '22:00', endTime: '07:00', title: '출장', remindMinutes: 10, privateToMe: true, revision: 4 }
  const realFetch = globalThis.fetch
  let sent: unknown
  globalThis.fetch = (async (path, options) => {
    if (String(path).startsWith('/api/calendar?month=')) return Response.json({ month: today.slice(0, 7),
      schedules: [range], labels: [{ id: 1, color: 'blue', name: '업무' }],
      dayLabels: [{ date: today, labelId: 1 }, { date: range.date, labelId: 1 }] })
    assert.equal(path, '/api/schedules/range/9')
    assert.equal(options?.method, 'PUT')
    sent = JSON.parse(String(options.body))
    return Response.json({ ...range, revision: 5 })
  }) as typeof fetch
  try {
    await act(async () => { root.render(createElement(CalendarPage)) })
    assert.match(doc.querySelector('.legend')!.textContent, /업무 1/)
    assert.equal(doc.querySelector('.schedule-list .time')!.textContent, timeRange(range))
    const edit = doc.querySelector('button[aria-label="출장 고치기"]')!
    assert.ok(edit instanceof win.HTMLButtonElement)
    await act(async () => { edit.click() })
    const fields = doc.querySelectorAll('.schedule-edit-form input[type=date]')
    assert.deepEqual([...fields].map(field => { assert.ok(field instanceof win.HTMLInputElement); return field.value }), [range.date, range.endDate])
    await act(async () => { doc.querySelector('.schedule-edit-form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
    const { id: _id, ...expected } = range
    assert.deepEqual(sent, expected)
    assert.equal(doc.querySelector('.schedule-list .time')!.textContent, timeRange(range))
  } finally {
    await act(async () => { root.unmount() })
    globalThis.fetch = realFetch
    await server.close()
    await win.happyDOM.close()
  }
})
