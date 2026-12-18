import assert from 'node:assert/strict'
import { test } from 'node:test'
import { setImmediate } from 'node:timers/promises'
const modulePath = '../src/calendarPhoto.ts'
const { photoStore } = await import(modulePath)

test('사진은 계정별 암호문으로만 저장하며 복호화·저장 실패 시 원본을 덮지 않는다', async t => {
  const records = new Map<string, Uint8Array>()
  let full = false
  function open(name: string) {
    const store = {
      get: () => ({ result: records.get(name) }),
      put(value: Uint8Array) {
        if (full) throw new Error('QuotaExceededError')
        records.set(name, value)
      },
      delete: () => records.delete(name),
    }
    const tx = { objectStore: () => store, oncomplete: () => {} }
    const request = { result: { transaction: () => tx, close() {} }, onsuccess: () => assert.fail() }
    queueMicrotask(() => { request.onsuccess(); tx.oncomplete() })
    return request
  }
  Object.assign(globalThis, { indexedDB: { open } })
  t.after(() => { Reflect.deleteProperty(globalThis, 'indexedDB') })
  const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt'])
  const a = photoStore({ name: 'A', key })
  const image = 'data:image/png;base64,YQ=='
  await a.savePhoto(image)
  const saved = records.get('A')!
  assert.ok(saved instanceof Uint8Array)
  assert.ok(!new TextDecoder().decode(saved).includes(image))
  const restored = photoStore({ name: 'A', key })
  await new Promise<void>(resolve => restored.subscribe(resolve))
  assert.equal(restored.currentPhoto(), image)
  const b = photoStore({ name: 'B', key })
  records.set('B', saved)
  b.subscribe(() => assert.fail())
  await setImmediate()
  assert.equal(b.currentPhoto(), null)
  await assert.rejects(b.savePhoto(null))
  assert.equal(records.get('B'), saved)
  full = true
  await assert.rejects(a.savePhoto('other'), /QuotaExceededError/)
  assert.equal(a.currentPhoto(), image)
  assert.equal(records.get('A'), saved)
})
