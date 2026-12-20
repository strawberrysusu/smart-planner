import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { afterEach, beforeEach, test } from 'node:test'
import { BrowserErrorCaptureEnum, Window } from 'happy-dom'
import {
  acceptPwaUpdate,
  getPwaUpdateState,
  registerServiceWorker,
  resetPwaForTest,
  type ServiceWorkerContainerLike,
} from '../src/pwa.ts'

const win = new Window({ url: 'http://localhost/calendar', settings: { errorCapture: BrowserErrorCaptureEnum.disabled } })
Object.assign(globalThis, { window: win, document: win.document })

class Emitter {
  private listeners = new Map<string, Set<() => void>>()

  addEventListener(type: string, listener: () => void) {
    const set = this.listeners.get(type) ?? new Set()
    set.add(listener)
    this.listeners.set(type, set)
  }

  removeEventListener(type: string, listener: () => void) {
    this.listeners.get(type)?.delete(listener)
  }

  emit(type: string) {
    for (const listener of this.listeners.get(type) ?? []) listener()
  }
}

class FakeWorker extends Emitter {
  state = 'installing'
  messages: unknown[] = []
  postMessage(message: unknown) {
    this.messages.push(message)
  }
}

class FakeRegistration extends Emitter {
  waiting: FakeWorker | null = null
  installing: FakeWorker | null = null
  updates = 0
  async update() {
    this.updates += 1
  }
}

class FakeContainer extends Emitter {
  controller: object | null = null
  registration = new FakeRegistration()
  async register() {
    return this.registration
  }
}

function flush() {
  return new Promise(resolve => setTimeout(resolve, 0))
}

beforeEach(() => resetPwaForTest())
afterEach(() => resetPwaForTest())

test('manifest는 standalone이고 새 일정·오늘 바로가기를 제공한다', () => {
  const manifest = JSON.parse(readFileSync(join(import.meta.dirname, '..', 'public', 'manifest.json'), 'utf8'))
  assert.equal(manifest.display, 'standalone')
  assert.equal(manifest.start_url, '/calendar')
  assert.deepEqual(manifest.shortcuts.map((shortcut: { url: string }) => shortcut.url), [
    '/calendar?action=new-event',
    '/calendar',
  ])
  assert.ok(manifest.icons.some((icon: { sizes: string }) => icon.sizes === '192x192'))
  assert.ok(manifest.icons.some((icon: { sizes: string }) => icon.sizes === '512x512'))
})

test('첫 설치에는 업데이트 안내를 띄우지 않는다', async () => {
  const container = new FakeContainer()
  const cleanup = registerServiceWorker(container as unknown as ServiceWorkerContainerLike, () => {})
  await flush()
  const worker = new FakeWorker()
  container.registration.installing = worker
  container.registration.emit('updatefound')
  worker.state = 'installed'
  container.registration.waiting = worker
  worker.emit('statechange')
  assert.equal(getPwaUpdateState().updateAvailable, false)
  cleanup()
})

test('새 버전이 준비되면 안내하고 수락하면 새 작업자에게 넘긴 뒤 다시 불러온다', async () => {
  const container = new FakeContainer()
  container.controller = {}
  let reloaded = 0
  const cleanup = registerServiceWorker(container as unknown as ServiceWorkerContainerLike, () => { reloaded += 1 })
  await flush()
  const worker = new FakeWorker()
  container.registration.installing = worker
  container.registration.emit('updatefound')
  worker.state = 'installed'
  container.registration.waiting = worker
  worker.emit('statechange')
  assert.equal(getPwaUpdateState().updateAvailable, true)

  assert.equal(acceptPwaUpdate(), true)
  assert.deepEqual(worker.messages, [{ type: 'SKIP_WAITING' }])
  assert.equal(reloaded, 0)
  container.emit('controllerchange')
  assert.equal(reloaded, 1)
  assert.equal(getPwaUpdateState().updateAvailable, false)
  cleanup()
})

test('등록이 차단되어 결과가 없어도 온라인 복귀와 탭 복귀가 안전하다', async t => {
  class BlockedContainer extends Emitter {
    controller = null
    async register() { return undefined }
  }
  const cleanup = registerServiceWorker(new BlockedContainer())
  t.after(cleanup)
  await flush()
  win.dispatchEvent(new win.Event('online'))
  win.document.dispatchEvent(new win.Event('visibilitychange'))
  assert.equal(getPwaUpdateState().updateAvailable, false)
  assert.equal(acceptPwaUpdate(), false)
})

test('등록된 작업자는 온라인 복귀와 탭 복귀 때 확인하고 해제 후에는 멈춘다', async () => {
  const container = new FakeContainer()
  const cleanup = registerServiceWorker(container)
  win.dispatchEvent(new win.Event('online'))
  assert.equal(container.registration.updates, 0)
  await flush()
  win.dispatchEvent(new win.Event('online'))
  win.document.dispatchEvent(new win.Event('visibilitychange'))
  assert.equal(container.registration.updates, 2)
  cleanup()
  win.dispatchEvent(new win.Event('online'))
  assert.equal(container.registration.updates, 2)
})

test('해제한 뒤 도착한 이전 등록 결과는 새 작업자를 덮어쓰지 않는다', async () => {
  const previous = new FakeContainer()
  let finish!: (value: FakeRegistration) => void
  previous.register = () => new Promise(resolve => { finish = resolve })
  const stop = registerServiceWorker(previous)
  stop()
  const current = new FakeContainer()
  const cleanup = registerServiceWorker(current)
  await flush()
  finish(previous.registration)
  await flush()
  win.dispatchEvent(new win.Event('online'))
  assert.equal(previous.registration.updates, 0)
  assert.equal(current.registration.updates, 1)
  cleanup()
})
