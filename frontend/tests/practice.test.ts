// 면접 연습의 계산(src/practice.ts)을 확인한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  clockText,
  durationText,
  mergeList,
  mergeQuestion,
  PRACTICE_SECONDS,
  practiceSummary,
  secondsLeft,
} from '../src/practice.ts'

test('고를 수 있는 연습 시간은 60, 90, 120초', () => {
  assert.deepEqual(PRACTICE_SECONDS, [60, 90, 120])
  assert.deepEqual(PRACTICE_SECONDS.map(durationText), ['1분', '1분 30초', '2분'])
  assert.equal(durationText(45), '45초')
})

test('시계 글자', () => {
  assert.equal(clockText(90), '1:30')
  assert.equal(clockText(120), '2:00')
  assert.equal(clockText(65), '1:05')
  assert.equal(clockText(5), '0:05')
  assert.equal(clockText(0), '0:00')
})

test('남은 초는 시작한 때부터 계산하고, 0 과 정한 시간 사이에 있다', () => {
  const start = 1_000_000
  assert.equal(secondsLeft(start, 90, start), 90)
  // 0.2초 지나도 아직 90 (올림)
  assert.equal(secondsLeft(start, 90, start + 200), 90)
  assert.equal(secondsLeft(start, 90, start + 1000), 89)
  assert.equal(secondsLeft(start, 90, start + 89_001), 1)
  assert.equal(secondsLeft(start, 90, start + 90_000), 0)
  // 다른 탭을 보느라 타이머가 한참 늦게 불려도 0 에서 멈춘다
  assert.equal(secondsLeft(start, 90, start + 500_000), 0)
  // 컴퓨터 시계가 뒤로 가도 정한 시간을 넘지 않는다
  assert.equal(secondsLeft(start, 60, start - 5000), 60)
})

test('연습 기록 글자', () => {
  assert.equal(practiceSummary(0, null), '아직 연습 안 함')
  assert.equal(practiceSummary(3, '2026-12-09'), '연습 3번 · 마지막 12월 9일')
  assert.equal(practiceSummary(1, '2027-01-01'), '연습 1번 · 마지막 1월 1일')
})

test('늦게 온 옛 값은 새 값을 덮지 않는다', () => {
  const now = { id: 1, question: '질문', answer: '새 답', answerRevision: 3, practiceCount: 5, lastPracticedOn: '2026-12-09' }
  // 연습 기록의 답이 늦게 왔는데 그 안의 답은 옛것(판 2)이다: 연습 횟수만 받아들인다
  const late = { ...now, answer: '옛 답', answerRevision: 2, practiceCount: 6, lastPracticedOn: '2026-12-10' }
  assert.deepEqual(mergeQuestion(now, late), { ...now, practiceCount: 6, lastPracticedOn: '2026-12-10' })
  // 답 저장의 답이 늦게 왔는데 연습 횟수는 옛것이다: 답만 받아들인다
  const saved = { ...now, answer: '더 새 답', answerRevision: 4, practiceCount: 4, lastPracticedOn: '2026-12-08' }
  assert.deepEqual(mergeQuestion(now, saved), { ...now, answer: '더 새 답', answerRevision: 4 })
  // 둘 다 같으면 그대로
  assert.deepEqual(mergeQuestion(now, { ...now }), now)
})

test('목록 전부를 받아도 방금 저장한 새 값은 남고, 지워진 질문은 빠지고, 새 질문은 들어온다', () => {
  const q = (id: number, answer: string, answerRevision: number, practiceCount: number) => ({
    id,
    question: `질문 ${id}`,
    answer,
    answerRevision,
    practiceCount,
    lastPracticedOn: practiceCount === 0 ? null : '2026-12-09',
  })
  // 화면: 1번 질문의 답을 방금 저장했다(판 2). 서버의 목록은 그 저장 전에 읽혔다(판 1)
  const screen = [q(1, '방금 저장한 답', 2, 0), q(2, '', 0, 3)]
  const late = [q(1, '옛 답', 1, 1), q(3, '', 0, 0)]
  assert.deepEqual(mergeList(screen, late), [
    { ...q(1, '방금 저장한 답', 2, 1) },
    q(3, '', 0, 0),
  ])
  // 처음 받을 때는 그대로
  assert.deepEqual(mergeList(undefined, late), late)
})
