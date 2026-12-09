// 추천 룰렛의 계산(src/roulette.ts)을 확인한다. Math.random 대신 정해 둔 수를 넣어서 결과를 미리 안다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { pickIndex, pickItem, spinFrames } from '../src/roulette.ts'

// 넣어 둔 수를 차례로 돌려주는 가짜 random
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
  // 1을 넘는 값이 와도 범위를 벗어나지 않는다
  assert.equal(pickIndex(4, fixed(1)), 3)
})

test('방금 나온 번호(avoid)는 다시 고르지 않는다', () => {
  // avoid = 1 이면 남은 0, 2, 3 중에서 고른다
  assert.equal(pickIndex(4, fixed(0), 1), 0)
  assert.equal(pickIndex(4, fixed(0.34), 1), 2)
  assert.equal(pickIndex(4, fixed(0.999), 1), 3)
  for (let i = 0; i < 200; i++) {
    assert.notEqual(pickIndex(5, Math.random, 2), 2)
  }
  // 두 개뿐이면 다른 하나가 나온다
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

// 추천 목록 10개 (id 는 101 ~ 110)
function tenItems() {
  return Array.from({ length: 10 }, (_, i) => ({ id: 101 + i, title: `항목${i}` }))
}

test('예전 방식 재현: "방금 나온 것"을 자리로 기억하면, 앞 항목을 지운 뒤 같은 항목이 또 나올 수 있다', () => {
  // 브라우저에서 본 순서 그대로: 0.35 로 돌리면 3번째(마라탕)가 나오고, 맨 앞을 지운 뒤 다시 0.35 로 돌리면 자리 3 을 빼고 고른다
  const items = tenItems()
  const first = pickIndex(items.length, fixed(0.35), null)
  const picked = items[first]
  const after = items.slice(1)
  const second = pickIndex(after.length, fixed(0.35), first)
  // 자리 3 은 이제 다른 항목이고, 방금 나온 항목은 자리 2 로 당겨져서 또 나온다 (고치기 전의 버그)
  assert.equal(after[second].id, picked.id)
})

test('pickItem: 앞·뒤 항목을 지우거나 더해도 방금 나온 항목(id)은 연달아 나오지 않는다', () => {
  const randoms = Array.from({ length: 50 }, (_, i) => i / 50)
  for (let p = 0; p < 10; p++) {
    const items = tenItems()
    const lastId = items[p].id
    // 다른 항목 하나를 지운 목록들 (앞쪽, 뒤쪽 모두) + 항목을 하나 더한 목록 + 순서가 바뀐 목록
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
  // 방금 나온 항목(105)이 지워진 목록: 빼고 고를 것이 없으니 random 그대로
  const without = items.filter((item) => item.id !== 105)
  assert.equal(pickItem(without, fixed(0), 105), 0)
  assert.equal(pickItem(without, fixed(0.999), 105), 8)
  // 처음 돌릴 때
  assert.equal(pickItem(items, fixed(0.35), null), 3)
  // 하나뿐이면 방금 나온 것이라도 그 하나 (안 고르면 룰렛이 멈출 곳이 없다)
  assert.equal(pickItem([{ id: 7 }], fixed(0.5), 7), 0)
  assert.equal(pickItem([], fixed(0.5), 7), -1)
  // 둘이면 번갈아 나온다
  assert.equal(pickItem([{ id: 1 }, { id: 2 }], fixed(0.1), 1), 1)
  assert.equal(pickItem([{ id: 1 }, { id: 2 }], fixed(0.9), 2), 0)
})

test('돌아가는 동안 보여 줄 번호: 길이가 맞고, 마지막은 멈출 곳, 같은 번호가 연달아 나오지 않는다', () => {
  for (let round = 0; round < 50; round++) {
    const frames = spinFrames(5, 3, Math.random, 12)
    assert.equal(frames.length, 12)
    assert.equal(frames[11], 3)
    for (let i = 1; i < 11; i++) {
      assert.notEqual(frames[i], frames[i - 1])
      assert.ok(frames[i] >= 0 && frames[i] < 5)
    }
  }
  // 하나뿐이면 계속 그 하나
  assert.deepEqual(spinFrames(1, 0, Math.random, 4), [0, 0, 0, 0])
})
