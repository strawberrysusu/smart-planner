import { test } from 'node:test'
import assert from 'node:assert/strict'
import { previewRepeat, weekdayOf } from '../src/ui/utils/repeatDraft.ts'

test('월요일 야간 일정과 일요일 회차를 기기 시간대와 무관하게 계산한다', () => {
  assert.equal(weekdayOf('2032-03-01'), 1)
  assert.equal(weekdayOf('2032-03-07'), 7)
  assert.equal(previewRepeat('2032-03-01','2032-03-02',{frequency:'WEEKLY',weekdays:[1],until:'2032-03-15'}).count,3)
})
test('월말 누락·윤년과 하루짜리 기본값을 처리한다', () => {
  assert.equal(previewRepeat('2028-01-29','2028-01-29',{frequency:'MONTHLY',weekdays:[],until:'2028-03-29'}).count,3)
  assert.equal(previewRepeat('2028-01-31','2028-01-31',{frequency:'MONTHLY',weekdays:[],until:'2028-03-31'}).count,2)
  assert.equal(previewRepeat('2028-01-31','2028-01-31').count,1)
})
test('빈 종료일, 100회 초과, 마지막 일정의 연도 초과를 막는다', () => {
  const check = (until:string) => previewRepeat('2027-01-01','2027-01-01',{frequency:'DAILY',weekdays:[],until})
  assert.ok(check('').error)
  assert.equal(check('2027-04-10').count,100)
  assert.ok(check('2027-04-11').error)
  assert.ok(previewRepeat('2999-12-29','2999-12-30',{frequency:'DAILY',weekdays:[],until:'2999-12-31'}).error)
})
