import assert from 'node:assert/strict'
import { test } from 'node:test'
const modulePath = '../src/resizePhoto.ts'
const { photoLongEdge, resizePhoto } = await import(modulePath)

test('화면 방향과 DPR을 반영하고 기본 1600, 최대 2560, 원본 크기를 지킨다', () => {
  for (const [w, h, sw, sh, dpr, edge] of [
    [6000, 4000, 1366, 768, 1, 1600],
    [6000, 4000, 1920, 1080, 1, 1920],
    [4000, 6000, 1080, 1920, 1.25, 2400],
    [6000, 4000, 2560, 1440, 1, 2560],
    [6000, 4000, 1440, 900, 2, 2560],
    [900, 1200, 2560, 1440, 2, 1200],
    [1800, 1200, 1920, 1080, 2, 1800],
  ]) assert.equal(photoLongEdge(w, h, sw, sh, dpr), edge)
})

test('달력 크기를 반영하고 캔버스 실패와 용량 초과 시 축소 후 재시도한다', async t => {
  const sizes: number[] = [], qualities: number[] = []
  const document = {
    querySelector: () => ({ clientWidth: 2500, clientHeight: 900 }),
    createElement: () => ({
      width: 0,
      getContext() {
        sizes.push(this.width)
        return this.width > 2000 ? null : { drawImage() {} }
      },
      toDataURL(type: string, quality: number) {
        qualities.push(quality)
        return `data:${type};base64,` + (this.width > 1600 ? 'A'.repeat(800_000) : 'YQ==')
      },
    }),
  }
  const globals = { document, createImageBitmap: async () => ({ width: 6000, height: 4000 }) }
  Object.assign(globalThis, globals)
  t.after(() => { for (const key of Object.keys(globals)) Reflect.deleteProperty(globalThis, key) })
  assert.equal(await resizePhoto(new File(['x'], 'photo', { type: 'image/jpeg' })), 'data:image/webp;base64,YQ==')
  assert.deepEqual(sizes, [2500, 2000, 1600])
  assert.deepEqual(qualities, [0.85, 0.78, 0.7, 0.85])
})

test('최종 저장 해상도와 달력의 비율·픽셀 밀도로 화질과 잘림을 구분한다', async () => {
  const { savedPhotoHints } = await import(modulePath)
  assert.deepEqual(savedPhotoHints(1200, 1800, 400, 600, 3), { width: 1200, height: 1800, small: false, suggestFit: false })
  assert.equal(savedPhotoHints(1920, 1080, 390, 700, 2).suggestFit, true)
  assert.equal(savedPhotoHints(1600, 900, 1280, 720, 2).small, true)
})
