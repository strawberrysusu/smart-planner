// 추천 룰렛의 계산(src/roulette.ts)을 확인한다. Math.random 대신 정해 둔 수를 넣어서 결과를 미리 안다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { pickIndex, spinFrames } from '../src/roulette.ts'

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
