// 목표 화면의 계산(src/goals.ts)을 확인한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { dDayKind, dDayText, goalDateText, msUntilNextSeoulMidnight, sortGoals } from '../src/goals.ts'
import { seoulToday } from '../src/koreaTime.ts'

test('목표 날짜 글자: 올해면 해를 빼고, 다른 해면 해를 붙인다', () => {
  assert.equal(goalDateText('2026-12-21', '2026-12-09'), '12월 21일 월요일까지')
  assert.equal(goalDateText('2027-03-31', '2026-12-09'), '2027년 3월 31일 수요일까지')
  assert.equal(goalDateText('2025-12-31', '2026-01-02'), '2025년 12월 31일 수요일까지')
})

test('D-day 글자: 남음, 그날, 지남', () => {
  assert.equal(dDayText('2026-12-21', '2026-12-09'), 'D-12')
  assert.equal(dDayText('2026-12-10', '2026-12-09'), 'D-1')
  assert.equal(dDayText('2026-12-09', '2026-12-09'), 'D-day')
  assert.equal(dDayText('2026-12-06', '2026-12-09'), '3일 지남')
  // 해를 넘어도 맞다
  assert.equal(dDayText('2027-01-01', '2026-12-31'), 'D-1')
  assert.equal(dDayText('2026-12-31', '2027-01-02'), '2일 지남')
})

test('D-day 는 한국 날짜로 센다: 한국 자정이 지나면 하루가 줄어든다', () => {
  // 2026-12-09 14:59 UTC = 한국 23:59 (아직 9일), 15:00 UTC = 한국 10일 0시
  assert.equal(dDayText('2026-12-21', seoulToday(new Date('2026-12-09T14:59:00Z'))), 'D-12')
  assert.equal(dDayText('2026-12-21', seoulToday(new Date('2026-12-09T15:00:00Z'))), 'D-11')
})

test('다음 한국 자정까지 남은 시간: 화면은 이 시간 뒤(+1초)에 오늘 날짜를 다시 구한다', () => {
  const HOUR = 60 * 60 * 1000
  // 한국 23:59:59 (UTC 14:59:59) → 1초
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-09T14:59:59Z')), 1000)
  // 한국 0시 정각 → 다음 0시까지 24시간, 그 1밀리초 뒤 → 24시간 - 1밀리초
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-09T15:00:00Z')), 24 * HOUR)
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-09T15:00:00.001Z')), 24 * HOUR - 1)
  // 한국 오전 9시 (UTC 0시) → 15시간
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-09T00:00:00Z')), 15 * HOUR)
  // 컴퓨터 시간대와 상관없다: 같은 순간이면 같은 값 (Date 는 순간만 담는다)
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-10T08:59:59+09:00')), 15 * HOUR + 1000)
  // 해를 넘는 자정도 같다: 한국 2026-12-31 23:00 → 1시간
  assert.equal(msUntilNextSeoulMidnight(new Date('2026-12-31T14:00:00Z')), HOUR)
})

test('타이머가 울리는 때(자정 + 1초)의 한국 날짜는 다음 날이고, D-day 가 하루 줄어든다', () => {
  const opened = new Date('2026-12-09T14:59:56Z') // 한국 23:59:56 에 목표 화면을 연다
  const firesAt = new Date(opened.getTime() + msUntilNextSeoulMidnight(opened) + 1000)
  assert.equal(seoulToday(opened), '2026-12-09')
  assert.equal(seoulToday(firesAt), '2026-12-10')
  assert.equal(dDayText('2026-12-10', seoulToday(opened)), 'D-1')
  assert.equal(dDayText('2026-12-10', seoulToday(firesAt)), 'D-day')
})

test('D-day 칸의 색 이름', () => {
  assert.equal(dDayKind('2026-12-08', '2026-12-09'), 'past')
  assert.equal(dDayKind('2026-12-09', '2026-12-09'), 'today')
  assert.equal(dDayKind('2026-12-16', '2026-12-09'), 'soon')
  assert.equal(dDayKind('2026-12-17', '2026-12-09'), 'later')
})

test('정렬: 안 한 것 먼저 날짜 순(날짜 없는 것은 뒤), 다 한 것은 맨 뒤', () => {
  const goals = [
    { id: 1, title: '다 한 것 (날짜 있음)', targetDate: '2026-01-01', done: true },
    { id: 2, title: '날짜 없음', targetDate: null, done: false },
    { id: 3, title: '3월', targetDate: '2027-03-31', done: false },
    { id: 4, title: '이번 주', targetDate: '2026-12-12', done: false },
    { id: 5, title: '다 한 것 (날짜 없음)', targetDate: null, done: true },
    { id: 6, title: '날짜 없음 2', targetDate: null, done: false },
    { id: 7, title: '이번 주 2', targetDate: '2026-12-12', done: false },
    { id: 8, title: '지남', targetDate: '2026-11-30', done: false },
  ]
  assert.deepEqual(
    sortGoals(goals).map((goal) => goal.id),
    [8, 4, 7, 3, 2, 6, 1, 5],
  )
  // 받은 목록은 그대로 둔다
  assert.equal(goals[0].id, 1)
})
