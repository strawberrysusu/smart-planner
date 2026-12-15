import assert from 'node:assert/strict'
import test from 'node:test'
import { calendarLabels, dayLabelChange, dayLabelIds, toggleLabel } from '../src/dayLabelChoices.ts'

const date = '2026-12-13'
const other = { customName: '미용실', customColor: 'teal' }

for (const position of ['처음', '중간']) {
  test(`기존 기타가 ${position}에 있어도 색을 유지해 맨 끝에 하나만 표시하고 일반 라벨 순서와 원래 번호를 보존한다`, () => {
    const old = { date, labelId: 42 }
    const next = { date: '2026-12-14', labelId: 4 }
    const legacy = { id: 42, name: '기타', color: 'blue' }
    const lesson = { id: 4, name: '수업', color: 'green' }
    const exam = { id: 2, name: '시험', color: 'red' }
    const labels = position === '처음' ? [legacy, lesson, exam] : [lesson, legacy, exam]
    const choices = calendarLabels({ labels, dayLabels: [old, next] })
    assert.deepEqual(choices.labels, [lesson, exam, { id: -1, name: '기타', color: 'blue' }])
    assert.deepEqual(choices.dayLabels, [{ date, labelId: -1 }, next])
    assert.equal(old.labelId, 42)
    assert.deepEqual(labels.map(l => l.id), position === '처음' ? [42, 4, 2] : [4, 42, 2])
    assert.equal(dayLabelChange(date, old, -1, other).body?.previousLabelId, 42)
    assert.equal(dayLabelChange(date, old, null).path, `/api/day-labels/${date}?labelId=42`)
  })
}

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

test('라벨을 여러 개 붙이고 떼며, 화면에서 본 나머지 라벨도 함께 보낸다', () => {
  assert.deepEqual(toggleLabel([3], 5), [3, 5])
  assert.deepEqual(toggleLabel([3, 5], 3), [5])
  assert.deepEqual(toggleLabel([3, 5], -1), [-1, 3, 5])
  const old = { date, labelId: 3, extraLabelIds: [5] }
  assert.deepEqual(dayLabelIds(old), [3, 5])
  assert.deepEqual(dayLabelIds(undefined), [])
  assert.deepEqual(JSON.parse(JSON.stringify(dayLabelChange(date, old, 3, undefined, [5, 7]).body)),
    { labelId: 3, previousLabelId: 3, extraLabelIds: [5, 7], previousExtraLabelIds: [5] })
  assert.equal(dayLabelChange(date, old, null).path, `/api/day-labels/${date}?labelId=3&extraLabelIds=5`)
})
