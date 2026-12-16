import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'
import { pendingRequest } from '../src/requestIds.ts'

test('서버 원본 기간과 미정 시각을 보존하고 기간 전체를 날짜별 스푼에 중복 합산하지 않는다', async () => {
  const server = await createServer({ root: fileURLToPath(new URL('../', import.meta.url)), configFile: false,
    server: { middlewareMode: true, hmr: false, watch: null } })
  try {
    const { makeEvent } = await server.ssrLoadModule('/src/ui/data/serverEvents.ts')
    const { eventSliceOnDay, spoonsForSlice } = await server.ssrLoadModule('/src/ui/utils/eventDay.ts')
    const base = { id: 12, date: '2026-12-11', endDate: '2026-12-13', startTime: '12:00',
      endTime: '12:00', title: '기간', privateToMe: false }
    const convert = (values: Record<string, unknown>) => makeEvent({ ...base, ...values }, undefined, '7', {}, 's-12')
    const { restAfter } = await server.ssrLoadModule('/src/ui/utils/restBuffer.ts')
    const timed = convert({})
    assert.deepEqual(restAfter(convert({endDate:'2026-12-31',endTime:'23:57'})),
      {date:'2026-12-31',startTime:'23:57',endDate:'2027-01-01',endTime:'00:12'})
    assert.equal(restAfter(convert({startTime:'00:00',endTime:'23:59'})),null)
    assert.equal(restAfter(convert({endTime:null,endDate:null})),null)
    assert.equal(timed.endDate, base.endDate)
    const one = convert({ endDate: base.date, startTime: '00:00', endTime: '12:00' })
    assert.equal(timed.spoons, one.spoons * 4)
    const amounts = ['2026-12-11','2026-12-12','2026-12-13'].map(d => spoonsForSlice(eventSliceOnDay(timed,d)))
    assert.equal(amounts.reduce((a,b)=>a+b,0), timed.spoons)
    const vacation = convert({startTime:'00:00',endTime:'23:59'})
    assert.equal(vacation.spoons,0); assert.equal(vacation.isAllDay,true)
    for (const d of ['2026-12-11','2026-12-12','2026-12-13']) assert.equal(eventSliceOnDay(vacation,d).event,vacation)
    assert.equal(eventSliceOnDay(vacation,'2026-12-14'),null)
    const noEnd = convert({endDate:null,startTime:'23:58',endTime:null})
    assert.equal(noEnd.sourceEndTime,null)
    assert.equal(eventSliceOnDay(noEnd,'2026-12-12'),null)
  } finally {await server.close()}
})

test('종료일만 바꾼 등록은 새 요청, 같은 기간의 재전송은 같은 요청이다', () => {
  const first = pendingRequest(null,{date:'2026-12-11',endDate:'2026-12-13'})
  assert.equal(pendingRequest(first,{...first.sent}).requestId, first.requestId)
  assert.notEqual(pendingRequest(first,{...first.sent,endDate:'2026-12-14'}).requestId, first.requestId)
})
