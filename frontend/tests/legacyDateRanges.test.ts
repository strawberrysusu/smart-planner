// 이 파일 한눈에 보기: legacyDateRanges.test.ts
// 이전 달력 화면(CalendarPage.tsx)에서도 여러 날 일정의 원본 날짜가 보존되는지 확인해요.
// 예를 들어 1월 중간 날짜에서 출장을 수정해도 원래 시작인 12월과 끝인 2월이 바뀌면 안 돼요.
// 앞의 두 검사는 계산 함수와 초안만 다뤄요. 마지막 검사는 모의 브라우저에 실제 React 화면을 띄우되 서버 응답은 직접 만들어요.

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
    // assert.equal로 그날의 항목이 한 건인지 보고, 이어서 원본 객체 자체가 그대로인지 살펴요.
    assert.equal(entries.length, 1)
    assert.equal(entries[0].schedule, range)
    assert.equal(entries[0].continued, day !== range.date)
  }
  assert.equal(timeRange(range), '2026-12-30 22:00 ~ 2027-02-01 07:00')
  assert.equal(inMonthView(range, '2027-01'), true)
  assert.equal(inMonthView(range, '2027-03'), false)
  assert.equal(showsOn(range, '2027-02-02'), false)
  // 끝 시각 하나만 00:00으로 바꿔요. 2월 1일 자정까지의 일정은 2월에 실제로 차지하는 시간이 없어요.
  const midnight = { ...range, endTime: '00:00' }
  assert.equal(showsOn(midnight, '2027-01-31'), true)
  assert.equal(showsOn(midnight, '2027-02-01'), false)
  assert.equal(inMonthView(midnight, '2027-02'), false)
  assert.equal(showsOn({ ...range, startTime: '00:00', endTime: '23:59' }, '2027-02-01'), true)
})

// 저장 전 입력을 글자로 바꿨다가 되살려요. 같은 내용은 같은 요청 번호, 종료일을 바꾸면 다른 번호가 나와야 중복 저장을 구별해요.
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
  // happy-dom의 Window로 버튼과 입력을 다룰 문서를 만들고 Vite로 실제 CalendarPage를 불러와요.
  // 여기서 만드는 server는 화면 코드 로딩용이에요. 자바 서버는 띄우지 않아요.
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
  const { default: CalendarPage } = await server.ssrLoadModule('/src/CalendarPage.tsx')
  const doc = win.document
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  const today = todayKey()
  const range = { id: 9, date: addDays(today, -40), endDate: addDays(today, 40), startTime: '22:00', endTime: '07:00', title: '출장', remindMinutes: 10, privateToMe: true, revision: 4 }
  // 원래 통신 함수(fetch)를 기억한 뒤 이 테스트의 함수로 바꿔요. 조회에는 예시 일정을, 수정에는 판 번호 5를 돌려줘요.
  // 보낸 내용을 sent에 남겨 서버에 실제로 쓰지 않고도 요청 주소·방식·내용을 검사할 수 있어요.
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
    // act는 그리기나 클릭으로 생긴 React의 화면 갱신을 기다리게 해요. querySelector는 조건에 맞는 첫 화면 요소를 찾아요.
    await act(async () => { root.render(createElement(CalendarPage)) })
    assert.match(doc.querySelector('.legend')!.textContent, /업무 1/)
    assert.equal(doc.querySelector('.schedule-list .time')!.textContent, timeRange(range))
    const edit = doc.querySelector('button[aria-label="출장 고치기"]')!
    assert.ok(edit instanceof win.HTMLButtonElement)
    await act(async () => { edit.click() })
    const fields = doc.querySelectorAll('.schedule-edit-form input[type=date]')
    assert.deepEqual([...fields].map(field => { assert.ok(field instanceof win.HTMLInputElement); return field.value }), [range.date, range.endDate])
    await act(async () => { doc.querySelector('.schedule-edit-form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
    // id는 주소에 들어가므로 본문 기대값에서 빼요. ...expected는 그 외의 모든 입력을 한데 모아요.
    const { id: _id, ...expected } = range
    assert.deepEqual(sent, expected)
    assert.equal(doc.querySelector('.schedule-list .time')!.textContent, timeRange(range))
  // 비교가 실패해도 finally는 실행돼요. 컴포넌트를 떼고 원래 통신 함수를 돌려놓고 Vite와 가상 창을 닫아요.
  } finally {
    await act(async () => { root.unmount() })
    globalThis.fetch = realFetch
    await server.close()
    await win.happyDOM.close()
  }
})
