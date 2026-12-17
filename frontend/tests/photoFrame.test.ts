import assert from 'node:assert/strict'
import { test, type TestContext } from 'node:test'
const modulePath = '../src/calendarPhoto.ts'
const { photoStore } = await import(modulePath)

const original = { zoom: 100, x: 50, y: 50 }
const adjusted = { zoom: 150, x: 25, y: 75 }
const image = 'data:image/png;base64,YQ=='

async function setup(t: TestContext) {
  const records = new Map<string, unknown>()
  let full = false
  function open(name: string) {
    const store = {
      get: (key: string) => ({ result: records.get(`${name}:${key}`) }),
      put(value: unknown, key: string) {
        if (full) throw new Error('QuotaExceededError')
        records.set(`${name}:${key}`, structuredClone(value))
      },
      delete: (key: string) => records.delete(`${name}:${key}`),
    }
    const tx = { objectStore: () => store, oncomplete: () => {} }
    const db = { transaction(table: string) { assert.equal(table, 'calendar'); return tx }, close() {} }
    const request = { result: db, onsuccess: () => assert.fail() }
    queueMicrotask(() => { request.onsuccess(); tx.oncomplete() })
    return request
  }
  Object.assign(globalThis, { indexedDB: { open } })
  t.after(() => { Reflect.deleteProperty(globalThis, 'indexedDB') })
  const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt'])
  const create = (name: string) => photoStore({ name, key })
  async function restore(name: string) {
    const store = create(name)
    await new Promise<void>(resolve => store.subscribe(resolve))
    return store
  }
  return { records, create, restore, fill: () => { full = true } }
}

test('프레임 없는 기존 사진은 중앙에서 열리고 조정값만 별도로 저장한다', async t => {
  const { records, create, restore } = await setup(t)
  await create('A').savePhoto(image)
  records.delete('A:frame')
  const photo = records.get('A:photo')
  const a = await restore('A')
  assert.equal(a.currentPhoto(), image)
  assert.deepEqual(a.framing, original)
  await a.saveFrame(adjusted)
  assert.ok(records.has('A:frame'))
  assert.equal(records.get('A:photo'), photo)
  assert.deepEqual((await restore('A')).framing, adjusted)
})

test('프레임 저장 실패 시 직전 조정값을 화면과 저장소에 유지한다', async t => {
  const { create, restore, fill } = await setup(t)
  const a = create('A')
  await a.savePhoto(image)
  await a.saveFrame(adjusted)
  fill()
  await assert.rejects(a.saveFrame({ ...adjusted, zoom: 180 }), /QuotaExceededError/)
  assert.deepEqual(a.framing, adjusted)
  assert.deepEqual((await restore('A')).framing, adjusted)
})

test('사진 해제는 해당 계정의 사진과 프레임만 초기화한다', async t => {
  const { records, create, restore } = await setup(t)
  const a = create('A')
  const b = create('B')
  await a.savePhoto(image)
  await b.savePhoto(image)
  await b.saveFrame(adjusted)
  assert.deepEqual((await restore('A')).framing, original)
  await a.saveFrame({ ...adjusted, x: 60 })
  await a.savePhoto(null)
  assert.equal(a.currentPhoto(), null)
  assert.deepEqual(a.framing, original)
  assert.ok(!records.has('A:photo') && !records.has('A:frame'))
  const other = await restore('B')
  assert.equal(other.currentPhoto(), image)
  assert.deepEqual(other.framing, adjusted)
})
