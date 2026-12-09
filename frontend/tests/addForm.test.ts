// 내 캘린더 "일정 추가" 칸의 값(addForm.ts)을 확인한다 (Codex 3차 3번, 독립 리뷰 C3)
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { clearedAfterAdd, EMPTY_ADD_FORM, readAddDraft } from '../src/addForm.ts'

test('맡겨 둔 칸을 되살린다: 쓰던 값과, 답을 못 받은 추가의 요청 번호', () => {
  const values = { startTime: '15:30', endTime: '', title: '반쯤 쓴 제목', remindMinutes: 10, privateToMe: true }
  const stored = { values, pending: { requestId: 'abc-1', sent: { ...values, date: '2026-12-15' } } }
  assert.deepEqual(readAddDraft(JSON.parse(JSON.stringify(stored))), stored)
})

test('모양이 틀린 값은 빈 칸으로, 요청 번호만 틀리면 쓰던 값은 살린다', () => {
  assert.deepEqual(readAddDraft(null), { values: EMPTY_ADD_FORM, pending: null })
  assert.deepEqual(readAddDraft({ values: { title: 3 } }), { values: EMPTY_ADD_FORM, pending: null })
  const values = { startTime: '09:00', endTime: '10:00', title: '치과', remindMinutes: null, privateToMe: false }
  assert.deepEqual(readAddDraft({ values, pending: { requestId: 7 } }), { values, pending: null })
})

test('추가에 성공하면 제목과 끝 시각만 비우고, 시작 시각·알림·나만 보기는 남긴다 (예전과 같은 모양)', () => {
  const values = { startTime: '15:30', endTime: '16:00', title: '치과', remindMinutes: 30, privateToMe: true }
  assert.deepEqual(clearedAfterAdd(values), { ...values, title: '', endTime: '' })
})
