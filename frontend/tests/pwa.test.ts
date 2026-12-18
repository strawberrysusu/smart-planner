import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import {
  acceptPwaUpdate,
  getPwaUpdateState,
  registerServiceWorker,
  resetPwaForTest,
  type ServiceWorkerContainerLike,
} from '../src/pwa.ts'

const win = new Window({ url: 'http://localhost/calendar' })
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
