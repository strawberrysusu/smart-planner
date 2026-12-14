import assert from 'node:assert/strict'
import { test } from 'node:test'
import { landingAngle, pickIndex, pickItem } from '../src/roulette.ts'

function fixed(...values: number[]) {
  let i = 0
  return () => values[i++ % values.length]
}

test('고를 것이 없으면 -1, 하나면 언제나 0', () => {
  assert.equal(pickIndex(0, fixed(0.5)), -1)
  assert.equal(pickIndex(1, fixed(0.99)), 0)
  assert.equal(pickIndex(1, fixed(0.5), 0), 0)
})

test('random 이 주는 수에 따라 0 ~ count-1 중 하나', () => {
  assert.equal(pickIndex(4, fixed(0)), 0)
  assert.equal(pickIndex(4, fixed(0.25)), 1)
  assert.equal(pickIndex(4, fixed(0.999)), 3)
  assert.equal(pickIndex(4, fixed(1)), 3)
})

test('방금 나온 번호(avoid)는 다시 고르지 않는다', () => {
  assert.equal(pickIndex(4, fixed(0), 1), 0)
  assert.equal(pickIndex(4, fixed(0.34), 1), 2)
  assert.equal(pickIndex(4, fixed(0.999), 1), 3)
  for (let i = 0; i < 200; i++) {
    assert.notEqual(pickIndex(5, Math.random, 2), 2)
  }
  assert.equal(pickIndex(2, fixed(0.7), 1), 0)
  assert.equal(pickIndex(2, fixed(0.1), 0), 1)
})

test('여러 번 고르면 모든 번호가 고르게 나온다 (avoid 를 써도)', () => {
  const counts = [0, 0, 0, 0]
  let previous: number | null = null
  for (let i = 0; i < 4000; i++) {
    const index = pickIndex(4, Math.random, previous)
    counts[index]++
    previous = index
  }
  for (const count of counts) {
    assert.ok(count > 800 && count < 1200, `한쪽으로 쏠림: ${counts.join(', ')}`)
  }
})

function tenItems() {
  return Array.from({ length: 10 }, (_, i) => ({ id: 101 + i, title: `항목${i}` }))
}

test('예전 방식 재현: "방금 나온 것"을 자리로 기억하면, 앞 항목을 지운 뒤 같은 항목이 또 나올 수 있다', () => {
  const items = tenItems()
  const first = pickIndex(items.length, fixed(0.35), null)
  const picked = items[first]
  const after = items.slice(1)
  const second = pickIndex(after.length, fixed(0.35), first)
  assert.equal(after[second].id, picked.id)
})

test('pickItem: 앞·뒤 항목을 지우거나 더해도 방금 나온 항목(id)은 연달아 나오지 않는다', () => {
  const randoms = Array.from({ length: 50 }, (_, i) => i / 50)
  for (let p = 0; p < 10; p++) {
    const items = tenItems()
    const lastId = items[p].id
    const variants = items
      .map((_, d) => items.filter((__, i) => i !== d))
      .filter((list) => list.some((item) => item.id === lastId))
    variants.push([...items, { id: 999, title: '새 항목' }])
    variants.push([...items].reverse())
    for (const list of variants) {
      for (const r of randoms) {
        const index = pickItem(list, () => r, lastId)
        assert.ok(index >= 0 && index < list.length)
        assert.notEqual(list[index].id, lastId, `p=${p} r=${r} 목록=${list.map((item) => item.id).join(',')}`)
      }
    }
  }
})

test('pickItem: 방금 나온 항목이 지워졌거나 처음이면 아무거나 고르고, 하나뿐이면 그 하나, 비면 -1', () => {
  const items = tenItems()
  const without = items.filter((item) => item.id !== 105)
  assert.equal(pickItem(without, fixed(0), 105), 0)
  assert.equal(pickItem(without, fixed(0.999), 105), 8)
  assert.equal(pickItem(items, fixed(0.35), null), 3)
  assert.equal(pickItem([{ id: 7 }], fixed(0.5), 7), 0)
  assert.equal(pickItem([], fixed(0.5), 7), -1)
  assert.equal(pickItem([{ id: 1 }, { id: 2 }], fixed(0.1), 1), 1)
  assert.equal(pickItem([{ id: 1 }, { id: 2 }], fixed(0.9), 2), 0)
})

test('landingAngle: 빈 목록이나 잘못된 당첨 번호는 회전하지 않는다', () => {
  const invalid = [
    [0, -1], [0, 0], [-1, 0], [2.5, 1], [Infinity, 0],
    [3, -1], [3, 3], [3, 1.5], [3, NaN],
  ]
  for (const [count, winner] of invalid) {
    assert.equal(landingAngle(725, count, winner), 725)
  }
  assert.equal(landingAngle(NaN, 3, 1), 0)
  assert.equal(landingAngle(Infinity, 3, 1), 0)
})

test('landingAngle: 한 항목은 다섯 바퀴 돌고 12시에 다시 멈춘다', () => {
  assert.equal(landingAngle(0, 1, 0), 1800)
  assert.equal(landingAngle(1800, 1, 0), 3600)
  assert.equal(landingAngle(90, 1, 0), 2160)
})

test('landingAngle: 네 칸 중 3시 방향의 1번은 시계 방향으로 270도 더 돌린다', () => {
  assert.equal(landingAngle(0, 4, 1), 2070)
  assert.equal(landingAngle(2070, 4, 3), 4050)
  assert.equal(landingAngle(-90, 4, 1), 1710)
})

test('landingAngle: 1~30개 모든 칸에서 연속 회전해도 5바퀴 이상 6바퀴 미만으로 당첨 칸 중심이 12시에 온다', () => {
  let current = 0
  for (let count = 1; count <= 30; count++) {
    for (let winner = 0; winner < count; winner++) {
      const next = landingAngle(current, count, winner)
      const delta = next - current
      const label = `count=${count} winner=${winner} current=${current}`
      assert.ok(delta >= 1800 && delta < 2160, label)
      const turns = next / 360 + winner / count
      assert.ok(Math.abs(turns - Math.round(turns)) < 1e-9, label)
      assert.ok(Math.abs(landingAngle(next, count, winner) - next - 1800) < 1e-9, label)
      current = next
    }
  }
})
