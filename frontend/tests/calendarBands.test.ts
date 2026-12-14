import { test } from 'node:test'
import assert from 'node:assert/strict'
import { calendarBands, lastCalendarDay } from '../src/ui/utils/calendarBands.ts'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const days = ['2026-12-06','2026-12-07','2026-12-08','2026-12-09','2026-12-10','2026-12-11','2026-12-12']
const next = ['2026-12-13','2026-12-14','2026-12-15','2026-12-16','2026-12-17','2026-12-18','2026-12-19']
const trip: CalendarEvent = { id:'s-1', title:'휴가', date:days[5], endDate:next[0], startTime:'00:00', endTime:'23:59', isAllDay:true, layer:'focus', icon:'event', spoons:0, notes:'' }

test('11~13일은 주 경계에서만 연결 표시를 바꾸고 같은 ID의 원본을 유지', () => {
  for (const mode of ['month','allDay'] as const) {
    const first = calendarBands([trip],days,mode)
    const last = calendarBands([trip],next,mode)
    assert.deepEqual(first.bands,[{event:trip,first:5,last:6,lane:0,fromPrevious:false,intoNext:true}])
    assert.deepEqual(last.bands,[{event:trip,first:0,last:0,lane:0,fromPrevious:true,intoNext:false}])
    assert.deepEqual(first.visible,[0,0,0,0,0,1,1])
    assert.equal(first.bands[0].event,last.bands[0].event)
  }
})

test('야간과 월말은 연결되지만 0시 종료는 새 날짜를 점유하지 않으며 종료 미정은 하루', () => {
  const night={ ...trip, date:'2028-02-29', endDate:null, isAllDay:false, startTime:'22:00', endTime:'07:00' }
  assert.equal(lastCalendarDay(night),'2028-03-01')
  assert.equal(lastCalendarDay({ ...night, endTime:'00:00' }),'2028-02-29')
  assert.equal(lastCalendarDay({ ...night, sourceEndTime:null }),'2028-02-29')
  const midnight={ ...trip, isAllDay:false, startTime:'22:00', endTime:'00:00' }
  assert.equal(calendarBands([midnight],next,'month').bands.length,0)
  assert.equal(calendarBands([midnight],days,'month').bands[0].intoNext,false)
  assert.equal(calendarBands([midnight],days,'allDay').bands.length,0)
})

test('다른 ID의 동명 일정은 합치지 않고, 겹치면 다른 줄, 맞닿지 않으면 빈 줄 재사용', () => {
  const one={ ...trip, date:days[0], endDate:days[3], id:'a' }
  const two={ ...trip, date:days[2], endDate:days[6], id:'b' }
  const three={ ...trip, date:days[4], endDate:days[5], id:'c' }
  const separate={...trip,date:days[6],endDate:days[6],id:'d'}
  const rows=calendarBands([three,two,one,separate],days,'month')
  assert.deepEqual(rows.bands.map(b=>[b.event.id,b.lane]),[['a',0],['b',1],['c',0]])
  assert.ok(!rows.ids.has('d'))
  assert.equal(calendarBands([separate],days,'allDay').bands.length,1)
})

test('4건 이상은 월간 더보기 대상으로 정확히 세고 주간에서는 모두 보임', () => {
  const events=Array.from({length:5},(_,i)=>({...trip,id:`s-${i}`}))
  const data=calendarBands(events,days,'month')
  assert.equal(data.ids.size,5); assert.equal(data.bands.length,3); assert.equal(data.visible[6],3)
  assert.equal(calendarBands(events,days,'allDay').bands.length,5)
})
