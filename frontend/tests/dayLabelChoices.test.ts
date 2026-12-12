import assert from 'node:assert/strict'
import test from 'node:test'
import { calendarLabels, dayLabelChange } from '../src/dayLabelChoices.ts'

const date = '2026-12-13'
const other = { customName: '미용실', customColor: 'teal' }

test('기존 기타가 있어도 한 칸만 표시하고 기존 번호·다른 날짜를 변경하지 않는다', () => {
  const old = { date, labelId: 42 }
  const next = { date: '2026-12-14', labelId: 4 }
  const labels = [{ id: 42, name: '기타', color: 'blue' }, { id: 4, name: '수업', color: 'green' }]
  const choices = calendarLabels({ labels, dayLabels: [old, next] })
  assert.deepEqual(choices.labels.map(l => [l.id, l.name]), [[-1, '기타'], [4, '수업']])
  assert.equal(choices.dayLabels[0].labelId, -1)
  assert.deepEqual(choices.dayLabels[1], next)
  assert.equal(old.labelId, 42)
  assert.equal(labels[0].id, 42)
  assert.equal(dayLabelChange(date, old, -1, other).body?.previousLabelId, 42)
  assert.equal(dayLabelChange(date, old, null).path, `/api/day-labels/${date}?labelId=42`)
})

test('새 계정·라벨 20개 계정 모두 기타를 선택해도 설정 라벨을 추가하지 않는다', () => {
  for (const count of [0, 20]) {
    const labels = Array.from({ length: count }, (_, i) => ({ id: i + 1, name: `라벨${i}`, color: 'gray' }))
    assert.equal(calendarLabels({ labels, dayLabels: [] }).labels.at(-1)?.name, '기타')
    assert.equal(labels.length, count)
  }
  const change = dayLabelChange(date, undefined, -1, other)
  assert.equal(change.method, 'PUT')
  assert.deepEqual(JSON.parse(JSON.stringify(change.body)), { labelId: -1, previousLabelId: 0, ...other })
})

test('기타 이름·색 수정, 일반 라벨로 교체, 해제 모두 화면에서 본 판 번호를 전송한다', () => {
  const old = { date, labelId: -1, customName: '예약', customColor: 'purple', customRevision: 'version-1' }
  const changed = dayLabelChange(date, old, -1, other)
  assert.deepEqual(changed.body, { labelId: -1, previousLabelId: -1, previousCustomRevision: 'version-1', ...other })
  assert.deepEqual(dayLabelChange(date, old, 3).body, { labelId: 3, previousLabelId: -1, previousCustomRevision: 'version-1' })
  assert.deepEqual(dayLabelChange(date, old, null), { method: 'DELETE', path: `/api/day-labels/${date}?labelId=-1&previousCustomRevision=version-1` })
})
