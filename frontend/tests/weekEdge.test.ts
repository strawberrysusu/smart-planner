import { test } from 'node:test'
import assert from 'node:assert/strict'
import { displayEdge, displayEdges, weekEdge, withPersonalEdge, withTeamEdge } from '../src/ui/utils/weekEdge.ts'
const row = { id: 1, title: '야간', date: '2032-03-31', endDate: '2032-04-01', startTime: '22:00', endTime: '07:00', privateToMe: false, remindMinutes: null, revision: 0 }
const base = { month: '2032-04', schedules: [row], dayLabels: [], labels: [] }
const days = ['2032-03-30','2032-03-31','2032-04-01']
const edge = weekEdge(days,base.month)!
test('이번 달에도 걸친 야간은 한 번만, 지난달 자정 종료와 이전 날짜를 각각 구별한다', () => {
  const extra = { ...base, month: edge.month, schedules: [row, { ...row, id: 2, endTime:'00:00' }, { ...row, id: 3, date:'2032-03-01', endDate:'2032-03-02' }] }
  assert.deepEqual(withPersonalEdge(base,extra,edge).schedules.map(s => s.id),[1,2])
  assert.equal(weekEdge(['1899-12-31','1900-01-01'],'1900-01'),null)
  assert.equal(weekEdge(['2032-04-01'],'2032-04'),null)
})
test('다음 달에만 시작하는 일정도 주간에 표시하며 다른 주는 제외한다', () => {
  const next = weekEdge(days,'2032-03')!
  const schedules = ['2032-04-01','2032-04-02'].map((date,i) => ({ ...row, id:i+2, date, endDate:date, endTime:'23:00' }))
  assert.deepEqual(withPersonalEdge({ ...base, month:'2032-03' },{ ...base,schedules },next).schedules.map(s=>s.id),[1,2])
})
test('팀과 회원이 일치해야 하며 같은 시각의 비공개 두 건을 합치지 않는다', () => {
  const masked = { ...row, id:null, privateToMe:true, title:'비공개 일정', endTime:'00:00' }
  const member = { userId:5, nickname:'동료', dayLabels:[], labels:[], schedules:[masked,masked] }
  const team = { teamId:9, teamName:'A', month:base.month, members:[{ ...member, schedules:[] }] }
  const adjacent = { ...team, month:edge.month, members:[member] }
  assert.equal(withTeamEdge(team,adjacent,edge).members[0].schedules.length,2)
  assert.equal(withTeamEdge(team,{...adjacent,teamId:7},edge),team)
  assert.equal(withTeamEdge(team,{...adjacent,members:[{...member,userId:4}]},edge).members[0].schedules.length,0)
})

test('31일 범위가 두 달 경계를 넘으면 인접한 달마다 가장자리를 나눈다', () => {
  const dates = ['2027-01-30', '2027-01-31', '2027-02-01', '2027-02-28', '2027-03-01']
  assert.deepEqual(displayEdges(dates, '2027-01', false), [
    { month: '2027-02', first: '2027-02-01', last: '2027-02-28' },
    { month: '2027-03', first: '2027-03-01', last: '2027-03-01' },
  ])
  assert.deepEqual(displayEdges(dates, '2027-01', true), [
    { month: '2027-02', first: '2027-02-01', last: '2027-02-28' },
    { month: '2027-03', first: '2027-03-01', last: '2027-03-02' },
  ])
  assert.deepEqual(displayEdges(null, '2026-12', false), [])
})

test('서쪽 시간대는 다음 달 첫날 서울 새벽 일정을 누락하지 않고 주 경계를 하루 연장한다', () => {
  const first = '2027-01-01'
  const next = { month: '2027-01', first, last: first }
  assert.equal(displayEdge(null, '2026-12', false), null)
  assert.deepEqual(displayEdge(null, '2026-12', true), next)
  assert.deepEqual(displayEdge(['2026-12-31'], '2026-12', true), next)
  assert.deepEqual(displayEdge(['2026-12-31', first], '2026-12', true), { ...next, last: '2027-01-02' })
  assert.equal(displayEdge(null, '2999-12', true), null)
})
