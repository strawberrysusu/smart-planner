// 이 파일 한눈에 보기: rangeMapping.test.ts
// 서버에서 받을 법한 일정을 직접 만들어 달력용 객체로 바꾸고, 하루별 계산과 휴식 추가까지 이어서 확인해요.
// 예를 들어 12월 31일 23:57에 끝난 일정에 휴식 15분을 붙이면 새해 첫날 00:12가 돼야 해요.
// assert.deepEqual은 이 결과의 날짜와 시각을 한 칸씩 비교해요. 실제 계정에 일정은 등록하지 않아요.

import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'
import { pendingRequest } from '../src/requestIds.ts'

test('서버 원본 기간과 미정 시각을 보존하고 기간 전체를 날짜별 스푼에 중복 합산하지 않는다', async () => {
  // Vite를 사용해 화면 모듈을 읽어요. import.meta.url은 지금 파일의 위치이고 ../는 그 상위 폴더예요.
  // async와 await로 로딩을 기다려요. 아래 finally에서 결과와 관계없이 이 임시 로더를 닫아요.
  const server = await createServer({ root: fileURLToPath(new URL('../', import.meta.url)), configFile: false,
    server: { middlewareMode: true, hmr: false, watch: null } })
  try {
    const { makeEvent } = await server.ssrLoadModule('/src/ui/data/serverEvents.ts')
    const { eventSliceOnDay, spoonsForSlice } = await server.ssrLoadModule('/src/ui/utils/eventDay.ts')
    const base = { id: 12, date: '2026-12-11', endDate: '2026-12-13', startTime: '12:00',
      endTime: '12:00', title: '기간', privateToMe: false }
    // ...base 다음 ...values를 펼쳐 같은 예시에서 검사할 부분만 바꿔요. convert({})는 바꾸지 않은 기본 예시예요.
    const convert = (values: Record<string, unknown>) => makeEvent({ ...base, ...values }, undefined, '7', {}, 's-12')
    const { restAfter } = await server.ssrLoadModule('/src/ui/utils/restBuffer.ts')
    const timed = convert({})
    assert.deepEqual(restAfter(convert({endDate:'2026-12-31',endTime:'23:57'})),
      {date:'2026-12-31',startTime:'23:57',endDate:'2027-01-01',endTime:'00:12'})
    assert.equal(restAfter(convert({startTime:'00:00',endTime:'23:59'})),null)
    assert.equal(restAfter(convert({endTime:null,endDate:null})),null)
    assert.equal(timed.endDate, base.endDate)
    // 11일 정오에서 13일 정오까지는 48시간이에요. 12시간 일정의 네 배인지와 날짜별로 나눠 더해도 원래 양인지 따로 확인해요.
    const one = convert({ endDate: base.date, startTime: '00:00', endTime: '12:00' })
    assert.equal(timed.spoons, one.spoons * 4)
    const amounts = ['2026-12-11','2026-12-12','2026-12-13'].map(d => spoonsForSlice(eventSliceOnDay(timed,d)))
    assert.equal(amounts.reduce((a,b)=>a+b,0), timed.spoons)
    const vacation = convert({startTime:'00:00',endTime:'23:59'})
    assert.equal(vacation.spoons,0); assert.equal(vacation.isAllDay,true)
    for (const d of ['2026-12-11','2026-12-12','2026-12-13']) assert.equal(eventSliceOnDay(vacation,d).event,vacation)
    assert.equal(eventSliceOnDay(vacation,'2026-12-14'),null)
    // 종료 미정은 표시용 시각을 채워도 sourceEndTime에 null이 남아야 해요. 자정 가까이에 잡힌 일을 다음 날까지 늘리면 실패해요.
    const noEnd = convert({endDate:null,startTime:'23:58',endTime:null})
    assert.equal(noEnd.sourceEndTime,null)
    assert.equal(eventSliceOnDay(noEnd,'2026-12-12'),null)
  } finally {await server.close()}
})

// 재전송할 때는 같은 번호여야 중복 등록을 피할 수 있어요. 종료일 하나만 바뀌면 새 요청이므로 notEqual로 다른지 확인해요.
test('종료일만 바꾼 등록은 새 요청, 같은 기간의 재전송은 같은 요청이다', () => {
  const first = pendingRequest(null,{date:'2026-12-11',endDate:'2026-12-13'})
  assert.equal(pendingRequest(first,{...first.sent}).requestId, first.requestId)
  assert.notEqual(pendingRequest(first,{...first.sent,endDate:'2026-12-14'}).requestId, first.requestId)
})
