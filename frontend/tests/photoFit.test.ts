import assert from 'node:assert/strict'
import { test, type TestContext } from 'node:test'
const modulePath = '../src/calendarPhoto.ts'
const { defaultFrame, photoStore } = await import(modulePath)

const image = 'data:image/png;base64,YQ=='
const legacy = { zoom: 140, x: 20, y: 70 }
const contain = { ...legacy, fit: 'contain' } as const

async function setup(t: TestContext) {
  const records = new Map<string, unknown>()
  let full = false
  function open(name: string) {
    const store = {
      get: (key: string) => ({ result: structuredClone(records.get(`${name}:${key}`)) }),
      put(value: unknown, key: string) {
        if (full) throw new Error('QuotaExceededError')
        records.set(`${name}:${key}`, structuredClone(value))
      },
      delete: (key: string) => records.delete(`${name}:${key}`),
    }
    const tx = { objectStore: () => store, oncomplete() {} }
    const request = { result: { transaction: () => tx, close() {} }, onsuccess() {} }
    queueMicrotask(() => { request.onsuccess(); tx.oncomplete() })
    return request
  }
  Object.assign(globalThis, { indexedDB: { open } })
  t.after(() => { Reflect.deleteProperty(globalThis, 'indexedDB') })
  const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt'])
  async function load(name: string) {
    const store = photoStore({ name, key })
    await new Promise<void>(resolve => store.subscribe(resolve))
    return store
  }
  return { load, records, fill: () => { full = true } }
}

test('fit 없는 기존 프레임은 cover 기본값과 호환되고 contain 변경 후에도 조정값을 유지한다', async t => {
  const { load, records } = await setup(t)
  assert.deepEqual(defaultFrame, { zoom: 100, x: 50, y: 50 })
  await (await load('A')).savePhoto(image)
  records.set('A:frame', legacy)
  const a = await load('A')
  assert.deepEqual(a.framing, legacy)
  await a.saveFrame({ ...a.framing, fit: 'contain' })
  assert.deepEqual((await load('A')).framing, contain)
})

test('contain은 계정별로 저장되며 사진 제거 시 해당 계정만 기본 프레임으로 돌아간다', async t => {
  const { load } = await setup(t)
  const a = await load('A')
  const b = await load('B')
  await a.savePhoto(image)
  await b.savePhoto(image)
  await a.saveFrame(contain)
  assert.deepEqual((await load('B')).framing, defaultFrame)
  await b.saveFrame({ ...defaultFrame, fit: 'contain' })
  await a.savePhoto(null)
  assert.deepEqual(a.framing, defaultFrame)
  const cleared = await load('A')
  assert.equal(cleared.currentPhoto(), null)
  assert.deepEqual(cleared.framing, defaultFrame)
  const other = await load('B')
  assert.equal(other.currentPhoto(), image)
  assert.deepEqual(other.framing, { ...defaultFrame, fit: 'contain' })
})

test('cover 저장에 실패하면 화면과 재로드 모두 직전 contain으로 복원된다', async t => {
  const { load, fill } = await setup(t)
  const a = await load('A')
  await a.savePhoto(image)
  await a.saveFrame(contain)
  fill()
  const pending = a.saveFrame({ ...legacy, fit: 'cover' })
  assert.equal(a.framing.fit, 'cover')
  await assert.rejects(pending, /QuotaExceededError/)
  assert.deepEqual(a.framing, contain)
  assert.deepEqual((await load('A')).framing, contain)
})
