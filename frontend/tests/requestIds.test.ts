// 이 파일 한눈에 보기: requestIds.test.ts
// 일정 추가에 붙이는 요청 번호를 검사해요. 예를 들어 '치과'를 저장한 뒤 답이 끊기면 재시도할 때 같은 번호를 써요.
// 서버가 같은 요청인지 알아보는 데 필요한 값이에요. 여기서는 번호를 만드는 화면 쪽 규칙만 확인해요.

// "일정 추가"의 요청 번호(requestIds.ts)를 확인한다 (독립 리뷰 C3)
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { newRequestId, pendingRequest } from '../src/requestIds.ts'

test('요청 번호는 서버가 받는 모양(영문·숫자·-, 64자 이하)이고 매번 다르다', () => {
  const a = newRequestId()
  const b = newRequestId()
  // assert.match는 글자가 정규식의 규칙에 맞는지 확인해요. ^와 $ 사이에 허용한 글자가 1~64개 들어와야 해요.
  // notEqual은 두 번 만든 번호가 서로 달라야 통과해요.
  assert.match(a, /^[A-Za-z0-9-]{1,64}$/)
  assert.notEqual(a, b)
})

test('답을 못 받은 것과 같은 내용을 다시 보내면 같은 번호, 내용을 바꾸면 새 번호', () => {
  const values = { date: '2026-12-15', startTime: '09:00', title: '치과' }
  // 첫 번째 null은 이전 시도가 없음이에요. ...values로 복사한 객체는 새로 만들어졌어도 안의 값은 같아요.
  // 세 번째 요청에서 제목만 바꿔 보내면 다른 번호를 써야 해요.
  const first = pendingRequest(null, values)
  const again = pendingRequest(first, { ...values })
  const changed = pendingRequest(first, { ...values, title: '치과 검진' })
  assert.equal(again.requestId, first.requestId)
  assert.notEqual(changed.requestId, first.requestId)
  assert.equal(changed.sent.title, '치과 검진')
})
