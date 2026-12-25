import { test } from 'node:test'
import assert from 'node:assert/strict'
import { previewRepeat, repeatSpan, weekdayOf } from '../src/ui/utils/repeatDraft.ts'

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
test('간격·지정 월일·매년·횟수·직접 날짜를 미리 계산한다', () => {
  assert.equal(previewRepeat('2032-01-01','2032-01-01',{frequency:'DAILY',weekdays:[],interval:2,until:'2032-01-07'}).count,4)
  assert.equal(previewRepeat('2032-01-05','2032-01-05',{frequency:'WEEKLY',weekdays:[1,3],interval:2,until:'2032-01-19'}).count,3)
  assert.equal(previewRepeat('2032-01-20','2032-01-20',{frequency:'MONTHLY',weekdays:[],monthDay:15,interval:2,until:'2032-05-20'}).count,3)
  assert.deepEqual(previewRepeat('2032-03-01','2032-03-01',{frequency:'YEARLY',weekdays:[],until:'2033-03-01'}),
    {count:2,error:'',last:'2033-03-01'})
  assert.deepEqual(previewRepeat('2032-01-01','2032-01-01',{frequency:'DAILY',weekdays:[],count:5}),
    {count:5,error:'',last:'2032-01-05'})
  assert.ok(previewRepeat('2032-01-01','2032-01-01',{frequency:'DAILY',weekdays:[],interval:4,count:100}).error)
  assert.deepEqual(previewRepeat('2032-01-01','2032-01-01',{frequency:'CUSTOM',dates:['2032-02-01','2032-01-10','2032-01-10']}),
    {count:3,error:'',last:'2032-02-01'})
  assert.ok(previewRepeat('2032-01-01','2032-01-01',{frequency:'CUSTOM',dates:[]}).error)
  assert.ok(previewRepeat('2032-01-01','2032-01-01',{frequency:'CUSTOM',dates:['2032-01-01']}).error)
  assert.ok(previewRepeat('2032-01-01','2032-01-01',{frequency:'CUSTOM',dates:['2033-01-02']}).error)
})
test('윤일이 끼면 매년 반복만 다음 해 같은 날짜까지 고를 수 있다', () => {
  const yearly = { frequency: 'YEARLY', weekdays: [] } as const
  const plan = (rule: { until?: string; count?: number }) => previewRepeat('2027-05-05', '2027-05-05', { ...yearly, weekdays: [], ...rule })
  assert.deepEqual(plan({ until: '2028-05-05' }), { count: 2, error: '', last: '2028-05-05' })
  assert.deepEqual(plan({ count: 2 }), { count: 2, error: '', last: '2028-05-05' })
  assert.match(plan({ until: '2028-05-06' }).error, /366일/)
  assert.match(plan({ count: 3 }).error, /366일/)
  assert.match(previewRepeat('2027-05-05', '2027-05-05', { frequency: 'MONTHLY', weekdays: [], until: '2028-05-05' }).error, /365일/)
  assert.equal(repeatSpan('2027-05-05', 'YEARLY'), 366)
  assert.equal(repeatSpan('2027-05-05', 'DAILY'), 365)
  for (const start of ['2026-12-25', '2027-02-28', '2028-02-29', '2028-03-01']) assert.equal(repeatSpan(start, 'YEARLY'), 365, start)
})
test('빈 종료일, 100회 초과, 마지막 일정의 연도 초과를 막는다', () => {
  const check = (until:string) => previewRepeat('2027-01-01','2027-01-01',{frequency:'DAILY',weekdays:[],until})
  assert.ok(check('').error)
  assert.equal(check('2027-04-10').count,100)
  assert.ok(check('2027-04-11').error)
  assert.ok(previewRepeat('2999-12-29','2999-12-30',{frequency:'DAILY',weekdays:[],until:'2999-12-31'}).error)
})
