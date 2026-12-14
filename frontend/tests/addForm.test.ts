// 이 파일 한눈에 보기: addForm.test.ts
// 일정 추가 초안의 변환 규칙을 확인해요. 예전 CalendarPage에서 쓰는 addForm.ts가 대상이에요.
// 예를 들어 저장 버튼을 누른 뒤 응답이 끊겨도 '치과'와 재시도용 번호를 함께 복구할 수 있어야 해요.
// test('상황', 함수)는 상황 하나를 등록해요. assert.deepEqual(실제, 기대)는 안에 든 값까지 비교하고 다르면 실패해요.

// 내 캘린더 "일정 추가" 칸의 값(addForm.ts)을 확인한다 (Codex 3차 3번, 독립 리뷰 C3)
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { clearedAfterAdd, EMPTY_ADD_FORM, readAddDraft } from '../src/addForm.ts'

test('맡겨 둔 칸을 되살린다: 쓰던 값과, 답을 못 받은 추가의 요청 번호', () => {
  const values = { startTime: '15:30', endTime: '', title: '반쯤 쓴 제목', remindMinutes: 10, privateToMe: true }
  // values는 입력 칸, pending은 성공을 아직 확인하지 못한 요청이에요. ...values에 날짜까지 합쳐 당시 보낸 내용을 만들어요.
  // 글자로 저장했다가 읽는 상황을 JSON.stringify와 JSON.parse로 재현해요. 실제 브라우저 저장소에는 쓰지 않아요.
  const stored = { values, pending: { requestId: 'abc-1', sent: { ...values, date: '2026-12-15' } } }
  assert.deepEqual(readAddDraft(JSON.parse(JSON.stringify(stored))), stored)
})

// 초안 전체가 깨진 경우와 요청 번호만 이상한 경우를 구별해요. 살릴 수 있는 글까지 지워지는 실수를 찾아낼 수 있어요.
test('모양이 틀린 값은 빈 칸으로, 요청 번호만 틀리면 쓰던 값은 살린다', () => {
  assert.deepEqual(readAddDraft(null), { values: EMPTY_ADD_FORM, pending: null })
  assert.deepEqual(readAddDraft({ values: { title: 3 } }), { values: EMPTY_ADD_FORM, pending: null })
  const values = { startTime: '09:00', endTime: '10:00', title: '치과', remindMinutes: null, privateToMe: false }
  assert.deepEqual(readAddDraft({ values, pending: { requestId: 7 } }), { values, pending: null })
})

// 직전 설정을 유지해 연달아 등록할 수 있어야 해요. ...values 뒤에 같은 이름을 쓰면 그 두 값만 바뀌어요.
test('추가에 성공하면 제목과 끝 시각만 비우고, 시작 시각·알림·나만 보기는 남긴다 (예전과 같은 모양)', () => {
  const values = { startTime: '15:30', endTime: '16:00', title: '치과', remindMinutes: 30, privateToMe: true }
  assert.deepEqual(clearedAfterAdd(values), { ...values, title: '', endTime: '' })
})
