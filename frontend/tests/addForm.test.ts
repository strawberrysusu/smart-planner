// 내 캘린더 "일정 추가" 칸의 값(addForm.ts)을 확인한다 (Codex 3차 3번, 독립 리뷰 C3)
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { clearedAfterAdd, EMPTY_ADD_FORM, readAddDraft, setAllDay } from '../src/addForm.ts'

test('맡겨 둔 칸을 되살린다: 쓰던 값과, 답을 못 받은 추가의 요청 번호', () => {
  const values = { ...EMPTY_ADD_FORM, startTime: '15:30', endTime: '', title: '반쯤 쓴 제목', location: '서울역', memo: '1층\n입구', remindMinutes: 10, privateToMe: true }
  const stored = { values, pending: { requestId: 'abc-1', sent: { ...values, date: '2026-12-15' } } }
  assert.deepEqual(readAddDraft(JSON.parse(JSON.stringify(stored))), stored)
})

test('모양이 틀린 값은 빈 칸으로, 요청 번호만 틀리면 쓰던 값은 살린다', () => {
  assert.deepEqual(readAddDraft(null), { values: EMPTY_ADD_FORM, pending: null })
  assert.deepEqual(readAddDraft({ values: { title: 3 } }), { values: EMPTY_ADD_FORM, pending: null })
  const values = { ...EMPTY_ADD_FORM, startTime: '09:00', endTime: '10:00', title: '치과', remindMinutes: null, privateToMe: false }
  assert.deepEqual(readAddDraft({ values, pending: { requestId: 7 } }), { values, pending: null })
})

test('추가에 성공하면 제목과 끝 시각만 비우고, 시작 시각·알림·나만 보기는 남긴다 (예전과 같은 모양)', () => {
  const values = { ...EMPTY_ADD_FORM, startTime: '15:30', endTime: '16:00', title: '치과', remindMinutes: 30, privateToMe: true }
  assert.deepEqual(clearedAfterAdd(values), { ...values, title: '', endTime: '' })
})

test('이전 버전의 초안과 미확인 요청에는 새 필드의 기본값을 채운다', () => {
  const old = { startTime: '11:00', endTime: '', title: '약속', remindMinutes: 5, privateToMe: false }
  const pending = { requestId: 'prev', sent: { ...old, date: '2026-12-15' } }
  const values = { ...EMPTY_ADD_FORM, ...old }
  assert.deepEqual(readAddDraft({ values: old, pending }), {
    values,
    pending: { requestId: 'prev', sent: { ...values, date: pending.sent.date } },
  })
})

test('종일 전환과 초안 복원 모두 시간과 알림을 해제하되 장소·메모는 지키고 성공하면 비운다', () => {
  const values = { ...EMPTY_ADD_FORM, title: '휴가', endTime: '14:00', remindMinutes: 30, location: '부산', memo: '표 확인' }
  const allDay = setAllDay(values, true)
  assert.deepEqual(allDay, { ...values, allDay: true, startTime: '00:00', endTime: '', remindMinutes: null })
  const stale = { ...values, allDay: true }
  const pending = { requestId: 'retry', sent: { ...stale, date: '2026-12-15' } }
  const restored = readAddDraft({ values: stale, pending })
  assert.deepEqual(restored.values, allDay)
  assert.deepEqual(restored.pending, { requestId: 'retry', sent: { ...allDay, date: pending.sent.date } })
  assert.deepEqual(setAllDay(allDay, false), { ...EMPTY_ADD_FORM, title: '휴가', location: '부산', memo: '표 확인' })
  assert.deepEqual(clearedAfterAdd(allDay), EMPTY_ADD_FORM)
})

test('새 필드의 타입이 잘못된 초안은 사용하지 않는다', () => {
  for (const invalid of [{ allDay: 'false' }, { memo: 5 }, { location: [] }]) {
    const values = { ...EMPTY_ADD_FORM, title: '잘못된 초안', ...invalid }
    assert.deepEqual(readAddDraft({ values }), { values: EMPTY_ADD_FORM, pending: null })
  }
})
