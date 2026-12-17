import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import type { ReactNode } from 'react'
import { createServer } from 'vite'
import { pendingRequest } from '../src/requestIds.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, {
  window: win,
  document: doc,
  localStorage: win.localStorage,
  sessionStorage: win.sessionStorage,
  IS_REACT_ACT_ENVIRONMENT: true,
})
const React = await import('react')
Object.assign(globalThis, { React })
const { act, createElement } = React
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const network = await vite.ssrLoadModule('/src/networkStatus.ts')
const { NetworkBanner } = await vite.ssrLoadModule('/src/NetworkBanner.tsx')
const { api, OFFLINE, setCurrentUserId, setRequestTimeoutMs, TIMED_OUT } = await vite.ssrLoadModule('/src/api.ts')

const realFetch = globalThis.fetch
let root: ReturnType<typeof createRoot> | undefined

function render(element: ReactNode) {
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  return act(async () => root!.render(element))
}

beforeEach(() => {
  network.resetNetworkStatusForTest()
  network.installNetworkListeners(win)()
  doc.body.replaceChildren()
})

afterEach(async () => {
  if (root !== undefined) {
    await act(async () => root!.unmount())
    root = undefined
  }
  doc.body.replaceChildren()
  globalThis.fetch = realFetch
  setCurrentUserId(null)
  setRequestTimeoutMs(20_000)
  network.resetNetworkStatusForTest()
})

after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

test('오프라인 배너는 연결이 끊긴 동안 계속 보이고 연결이 돌아오면 사라진다', async () => {
  await render(createElement(NetworkBanner))
  assert.equal(doc.querySelector('[data-network-banner]'), null)

  await act(async () => {
    win.dispatchEvent(new win.Event('offline'))
  })
  const banner = doc.querySelector('[data-network-banner="offline"]')
  assert.ok(banner)
  assert.equal(banner.getAttribute('role'), 'status')
  assert.match(banner.textContent ?? '', /오프라인/)

  await act(async () => {
    await new Promise(resolve => setTimeout(resolve, 15))
  })
  assert.equal(doc.querySelector('[data-network-banner="offline"]'), banner)

  await act(async () => {
    win.dispatchEvent(new win.Event('online'))
  })
  assert.equal(doc.querySelector('[data-network-banner]'), null)
})

test('느린 요청 안내와 서버 무응답 안내를 구분하고 응답이 오면 지운다', async () => {
  await render(createElement(NetworkBanner))

  let slow: { responded(): void; failed(): void; end(): void } | undefined
  await act(async () => {
    slow = network.beginNetworkRequest(10)
    await new Promise(resolve => setTimeout(resolve, 30))
  })
  assert.match(doc.querySelector('[data-network-banner="slow"]')?.textContent ?? '', /느려요/)
  await act(async () => {
    slow!.responded()
    slow!.end()
  })
  assert.equal(doc.querySelector('[data-network-banner]'), null)

  const failed = network.beginNetworkRequest(10_000)
  await act(async () => {
    failed.failed()
    failed.end()
  })
  assert.match(doc.querySelector('[data-network-banner="unresponsive"]')?.textContent ?? '', /서버가 응답하지 않았어요/)
  await act(async () => {
    const ok = network.beginNetworkRequest(10_000)
    ok.responded()
    ok.end()
  })
  assert.equal(doc.querySelector('[data-network-banner]'), null)
})

test('오프라인에서는 요청을 보내지 않고 안내를 돌려주며, 연결 뒤 같은 요청 번호로 다시 보낸다', async () => {
  const stop = network.installNetworkListeners(win)
  const sent: { path: string; body: unknown }[] = []
  globalThis.fetch = (async (path: string, init?: { body?: string }) => {
    sent.push({ path, body: init?.body ? JSON.parse(init.body) : undefined })
    return Response.json({ id: 1 })
  }) as typeof fetch
  try {
    setCurrentUserId(7)
    win.dispatchEvent(new win.Event('offline'))

    const read = await api('GET', '/api/calendar?month=2026-12')
    assert.equal(read.ok, false)
    assert.equal(read.status, 0)
    assert.equal(read.code, OFFLINE)
    assert.match(read.message, /오프라인/)
    assert.doesNotMatch(read.message, /너무 늦어서/)

    const body = { title: '치과', date: '2026-12-17', requestId: '' }
    const pending = pendingRequest(null, body)
    const write = await api('POST', '/api/schedules', { ...pending.sent, requestId: pending.requestId })
    assert.equal(write.ok, false)
    assert.equal(write.status, 0)
    assert.equal(write.code, OFFLINE)
    assert.match(write.message, /오프라인.*저장하지 못했어요/)
    assert.notEqual(write.message, read.message)
    assert.equal(sent.length, 0)

    win.dispatchEvent(new win.Event('online'))
    const retried = pendingRequest(pending, { ...body })
    assert.equal(retried.requestId, pending.requestId)
    const saved = await api('POST', '/api/schedules', { ...retried.sent, requestId: retried.requestId })
    assert.equal(saved.ok, true)
    assert.equal(sent.length, 1)
    assert.deepEqual(sent[0], {
      path: '/api/schedules',
      body: { ...body, requestId: pending.requestId },
    })
  } finally {
    globalThis.fetch = realFetch
    stop()
  }
})

test('온라인인데 응답이 없으면 시간 초과와 새로고침 확인 안내를 쓰고 서버 무응답 상태를 남긴다', async () => {
  const stop = network.installNetworkListeners(win)
  setCurrentUserId(7)
  setRequestTimeoutMs(50)
  globalThis.fetch = ((_path: string, init?: { signal?: AbortSignal }) =>
    new Promise((_resolve, reject) => {
      init?.signal?.addEventListener('abort', () => reject(new DOMException('멈춤', 'AbortError')))
    })) as typeof fetch
  try {
    const timedOut = await api('POST', '/api/schedules', { title: '치과' })
    assert.equal(timedOut.ok, false)
    assert.equal(timedOut.status, 0)
    assert.equal(timedOut.code, TIMED_OUT)
    assert.match(timedOut.message, /너무 늦어서/)
    assert.equal(network.getNetworkState().unresponsive, true)

    globalThis.fetch = (async () => Response.json({ ok: true })) as typeof fetch
    const ok = await api('GET', '/api/auth/me')
    assert.equal(ok.ok, true)
    assert.equal(network.getNetworkState().unresponsive, false)
  } finally {
    globalThis.fetch = realFetch
    stop()
  }
})
