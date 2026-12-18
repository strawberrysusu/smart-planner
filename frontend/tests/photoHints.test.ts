import assert from 'node:assert/strict'
import { test } from 'node:test'
const modulePath = '../src/resizePhoto.ts'
const { photoHints } = await import(modulePath)

test('작은 사진 안내와 전체 보기 제안은 독립적으로 판단한다', () => {
  for (const [width, height, small, suggestFit] of [
    [600, 1800, true, true], [1400, 1400, false, false], [3000, 800, false, true],
    [640, 480, true, false], [1800, 1200, false, false], [1200, 2000, false, false],
    [2200, 1000, false, false], [1199, 1000, true, false],
  ] as const) {
    assert.deepEqual(photoHints(width, height), { small, suggestFit }, `${width}x${height}`)
  }
})
