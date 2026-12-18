import assert from 'node:assert/strict'
import { test, type TestContext } from 'node:test'
const modulePath = '../src/resizePhoto.ts'
const { resizePhoto } = await import(modulePath)

const photo = (type = 'image/jpeg') => new File(['photo'], 'photo', { type })
const data = (type: string) => `data:${type};base64,YQ==`

function setup(t: TestContext) {
  const bitmap = { width: 8000, height: 5000, close: t.mock.fn() }
  const decode = t.mock.fn(async () => bitmap)
  const drawImage = t.mock.fn()
  const canvas = { getContext: () => ({ drawImage }), toDataURL: data }
  const create = t.mock.method(URL, 'createObjectURL', () => 'blob:photo')
  const revoke = t.mock.method(URL, 'revokeObjectURL', () => {})
  const options = { width: 300, height: 600, fail: false }
  class Image {
    naturalWidth = options.width
    naturalHeight = options.height
    onload!: () => void
    onerror!: () => void
    set src(url: string) {
      assert.equal(url, 'blob:photo')
      queueMicrotask(() => options.fail ? this.onerror() : this.onload())
    }
  }
  const globals = { Image, createImageBitmap: decode, document: { createElement: () => canvas } }
  Object.assign(globalThis, globals)
  t.after(() => { for (const key of Object.keys(globals)) Reflect.deleteProperty(globalThis, key) })
  return { bitmap, decode, drawImage, canvas, create, revoke, options }
}

test('20 MB·4천만 픽셀 경계에서 비율을 유지해 WebP로 축소하고 비트맵을 닫는다', async t => {
  const { bitmap, drawImage, create } = setup(t)
  assert.equal(await resizePhoto({ type: 'image/jpeg', size: 20 * 1024 * 1024 }), data('image/webp'))
  assert.deepEqual(drawImage.mock.calls[0].arguments, [bitmap, 0, 0, 1600, 1000])
  assert.equal(bitmap.close.mock.callCount(), 1)
  assert.equal(create.mock.callCount(), 0)
})

test('비트맵 API가 없고 WebP 요청이 PNG를 반환하면 작은 사진은 확대 없이 JPEG로 저장한다', async t => {
  const { canvas, drawImage, revoke } = setup(t)
  Reflect.deleteProperty(globalThis, 'createImageBitmap')
  canvas.toDataURL = type => data(type === 'image/webp' ? 'image/png' : type)
  assert.equal(await resizePhoto(photo()), data('image/jpeg'))
  assert.deepEqual(drawImage.mock.calls[0].arguments.slice(1), [0, 0, 300, 600])
  assert.deepEqual(revoke.mock.calls[0].arguments, ['blob:photo'])
})

test('비트맵 실패 시 Image로 재시도하고 WebP 예외 시 PNG 투명도를 보존한다', async t => {
  const { decode, canvas, revoke } = setup(t)
  decode.mock.mockImplementation(async () => { throw new Error() })
  canvas.toDataURL = type => {
    if (type === 'image/webp') throw new Error()
    return data(type)
  }
  assert.equal(await resizePhoto(photo('image/png')), data('image/png'))
  assert.equal(revoke.mock.callCount(), 1)
})

test('비이미지, 빈 파일, 20 MB 초과는 디코딩 전에 거부한다', async t => {
  const { decode, create } = setup(t)
  await assert.rejects(resizePhoto(photo('text/plain')), /Invalid photo/)
  await assert.rejects(resizePhoto(new File([], 'empty', { type: 'image/png' })), /Invalid photo/)
  await assert.rejects(resizePhoto({ type: 'image/jpeg', size: 20 * 1024 * 1024 + 1 }), /20 MB/)
  assert.equal(decode.mock.callCount(), 0)
  assert.equal(create.mock.callCount(), 0)
})

test('디코딩 실패와 해상도 초과 시 객체 URL을 해제하고 그리지 않는다', async t => {
  const { options, revoke, drawImage } = setup(t)
  Reflect.deleteProperty(globalThis, 'createImageBitmap')
  options.fail = true
  await assert.rejects(resizePhoto(photo()), /decoding/)
  options.fail = false
  options.width = 10000
  options.height = 4001
  await assert.rejects(resizePhoto(photo()), /dimensions/)
  assert.equal(revoke.mock.callCount(), 2)
  assert.equal(drawImage.mock.callCount(), 0)
})

test('잘못된 크기나 빈 인코딩 결과를 거부하고 비트맵을 닫는다', async t => {
  const { bitmap, canvas } = setup(t)
  bitmap.width = 0
  await assert.rejects(resizePhoto(photo()), /dimensions/)
  bitmap.width = 100
  canvas.toDataURL = type => `data:${type};base64,`
  await assert.rejects(resizePhoto(photo()), /encoding/)
  assert.equal(bitmap.close.mock.callCount(), 2)
})
