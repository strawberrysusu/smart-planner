// "일정 추가"의 요청 번호(requestIds.ts)를 확인한다 (독립 리뷰 C3)
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { newRequestId, pendingRequest } from '../src/requestIds.ts'

test('요청 번호는 서버가 받는 모양(영문·숫자·-, 64자 이하)이고 매번 다르다', () => {
  const a = newRequestId()
  const b = newRequestId()
  assert.match(a, /^[A-Za-z0-9-]{1,64}$/)
  assert.notEqual(a, b)
})

test('답을 못 받은 것과 같은 내용을 다시 보내면 같은 번호, 내용을 바꾸면 새 번호', () => {
  const values = { date: '2026-12-15', startTime: '09:00', title: '치과' }
  const first = pendingRequest(null, values)
  const again = pendingRequest(first, { ...values })
  const changed = pendingRequest(first, { ...values, title: '치과 검진' })
  assert.equal(again.requestId, first.requestId)
  assert.notEqual(changed.requestId, first.requestId)
  assert.equal(changed.sent.title, '치과 검진')
})
