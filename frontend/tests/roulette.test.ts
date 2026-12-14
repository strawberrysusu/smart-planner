import assert from 'node:assert/strict'
import { test } from 'node:test'
import { landingAngle, pickIndex, shuffleItems } from '../src/roulette.ts'

test('빈 목록과 잘못된 개수에는 당첨자가 없고, 하나라면 반드시 당첨된다', () => {
  for (const n of [-1, 0, 1.5, NaN, 257]) assert.equal(pickIndex(n), -1)
  assert.equal(pickIndex(1), 0)
})

test('1~30칸에서 256개 입력을 전수 검사하면 모든 칸의 유효 입력 수가 같다', () => {
  for (let count = 1; count <= 30; count++) {
    const hits = Array(count).fill(0)
    for (let byte = 0; byte < 256; byte++) {
      let draws = 0
      const index = pickIndex(count, () => draws++ === 0 ? byte : 0)
      if (draws <= 1) hits[index]++
      else assert.equal(index, 0)
    }
    assert.deepEqual(hits, Array(count).fill(Math.floor(256 / count)))
  }
})

test('남는 난숫값은 여러 번 연속되어도 버리고 직전 당첨 칸도 다시 고른다', () => {
  const bytes = [9, 255, 250, 249, 10]
  const draw = () => bytes.shift()!
  assert.equal(pickIndex(10, draw), 9)
  assert.equal(pickIndex(10, draw), 9)
  assert.equal(pickIndex(11, draw), 10)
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
  assert.equal(landingAngle(360, 1, 0), 2160)
  assert.equal(landingAngle(90, 1, 0), 1800)
})

test('landingAngle: 네 칸 중 3시 방향의 1번은 시계 방향으로 1710도 돌린다', () => {
  assert.equal(landingAngle(0, 4, 1), 1710)
  assert.equal(landingAngle(1710, 4, 3), 3330)
  assert.equal(landingAngle(-90, 4, 1), 1710)
})

test('landingAngle: 1~30개 모든 칸에서 연속 회전해도 네 바퀴 반 이상 다섯 바퀴 반 미만으로 당첨 칸 중심이 12시에 온다', () => {
  let current = 0
  for (let count = 1; count <= 30; count++) {
    for (let winner = 0; winner < count; winner++) {
      const next = landingAngle(current, count, winner)
      const delta = next - current
      const label = `count=${count} winner=${winner} current=${current}`
      assert.ok(delta >= 1620 - 1e-8 && delta < 1980 - 1e-8, label)
      const turns = next / 360 + winner / count
      assert.ok(Math.abs(turns - Math.round(turns)) < 1e-9, label)
      assert.ok(Math.abs(landingAngle(next, count, winner) - next - 1800) < 1e-9, label)
      current = next
    }
  }
})

test('landingAngle: 모든 출발 칸에서 네 바퀴 반 이상 도는 가장 가까운 시계 방향 목표에 멈춘다', () => {
  for (let count = 1; count <= 30; count++) {
    for (let from = 0; from < count; from++) {
      const current = landingAngle(0, count, from)
      for (let to = 0; to < count; to++) {
        const remaining = (from - to + count) % count
        const expected = (remaining * 2 < count ? 1800 : 1440) + remaining * 360 / count
        const actual = landingAngle(current, count, to) - current
        assert.ok(Math.abs(actual - expected) < 1e-9, `count=${count} from=${from} to=${to}`)
      }
    }
  }
})

test('판 섞기는 원본을 유지하고 네 칸의 24가지 배치를 각각 한 번씩 만든다', () => {
  const source = Object.freeze([1, 2, 3, 4])
  const orders = new Set<string>()
  for (let a = 0; a < 4; a++) {
    for (let b = 0; b < 3; b++) {
      for (let c = 0; c < 2; c++) {
        const bytes = [a, b, c]
        const next = shuffleItems(source, () => bytes.shift()!)
        orders.add(next.join(','))
        assert.deepEqual(next.toSorted(), source)
      }
    }
  }
  assert.equal(orders.size, 24)
  assert.deepEqual(shuffleItems([]), [])
  assert.deepEqual(shuffleItems([1]), [1])
})
