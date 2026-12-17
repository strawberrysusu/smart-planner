import assert from 'node:assert/strict'
import { test } from 'node:test'
import { setImmediate } from 'node:timers/promises'
const modulePath = '../src/calendarPhoto.ts'
const { currentPhoto, savePhoto } = await import(modulePath)

test('사진은 저장·해제 완료 후에만 바뀌고 중단 시 원본을 유지한다', async t => {
  const store = { put: t.mock.fn(), delete: t.mock.fn() }
  const tx = { objectStore: () => store, oncomplete: () => assert.fail(), onabort: () => assert.fail() }
  const db = { transaction: () => tx, close() {} }
  function open() {
    const request = { result: db, onsuccess: () => assert.fail() }
    queueMicrotask(() => request.onsuccess())
    return request
  }
  Object.assign(globalThis, { indexedDB: { open } })
  t.after(() => { Reflect.deleteProperty(globalThis, 'indexedDB') })

  for (const [value, before, abort] of [['original', null, false], ['new', 'original', true], [null, 'original', false]] as const) {
    const pending = savePhoto(value)
    await setImmediate()
    const method = value ? store.put : store.delete
    assert.deepEqual(method.mock.calls.at(-1)?.arguments, value ? [value, 'photo'] : ['photo'])
    assert.equal(currentPhoto(), before)
    if (abort) {
      tx.onabort()
      await assert.rejects(pending)
    } else {
      tx.oncomplete()
      await pending
    }
    assert.equal(currentPhoto(), abort ? before : value)
  }
})
