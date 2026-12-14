// 내 달력 / 팀 달력 구분 도구(src/ui/data/eventSource.ts)를 확인한다. 실행: frontend 폴더에서 npm test
import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  eventSourceMeta,
  eventSourceMetaFor,
  eventSourceOf,
} from '../src/ui/data/eventSource.ts'

test('저장된 source 가 있으면 그 값을 그대로 쓴다', () => {
  assert.equal(eventSourceOf({ id: 's-1', source: 'team' }), 'team')
  assert.equal(eventSourceOf({ id: 't-3-1', source: 'personal' }), 'personal')
})

test('source 가 없는 예전 일정은 id 접두사로 구분한다', () => {
  assert.equal(eventSourceOf({ id: 's-12' }), 'personal')
  assert.equal(eventSourceOf({ id: 't-7-12' }), 'team')
  assert.equal(eventSourceOf({ id: 't-7-2026-12-13-09:00' }), 'team')
})

test('내 달력은 실선, 팀 달력은 점선으로 보여 준다', () => {
  const personal = eventSourceMeta({ id: 's-1' })
  const team = eventSourceMeta({ id: 't-7-1' })

  assert.equal(personal.label, '내 달력')
  assert.equal(personal.icon, 'person')
  assert.match(personal.chipBorderClass, /solid/)

  assert.equal(team.label, '팀 달력')
  assert.equal(team.icon, 'groups')
  assert.match(team.chipBorderClass, /dashed/)
})

test('켜고 끄는 색도 달력마다 다르다', () => {
  const personal = eventSourceMetaFor('personal')
  const team = eventSourceMetaFor('team')

  assert.notEqual(personal.switchOnClass, team.switchOnClass)
  assert.notEqual(personal.accentClass, team.accentClass)
  assert.notEqual(personal.badgeClass, team.badgeClass)
})
