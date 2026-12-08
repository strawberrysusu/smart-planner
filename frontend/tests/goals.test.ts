// 목표 화면의 계산(src/goals.ts)을 확인한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { dDayKind, dDayText, goalDateText, sortGoals } from '../src/goals.ts'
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
