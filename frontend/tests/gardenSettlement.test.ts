import assert from 'node:assert/strict'
import { test, after, afterEach } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement, useCallback, useState } from 'react'
import { createServer } from 'vite'
import { startGarden, settle } from '../src/garden/garden.ts'
import { deferredResponse } from './deferredResponse.ts'

const win = new Window({ url: 'http://localhost/calendar' })
const original = globalThis.fetch
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false,
  server: { middlewareMode: true, hmr: false, watch: null, ws: false },
})
const { useGardenSettlement } = await vite.ssrLoadModule('/src/garden/useGarden.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const tasks = [{ dueDate: '2026-12-31', spoons: 4, completed: false }]
const reply = () => Response.json({ month: '2026-12', labels: [], dayLabels: [], schedules: [] })
let root: ReturnType<typeof createRoot>
function Fixture() {
  const [g, set] = useState(() => startGarden('2026-12-31', 10))
  const send = useCallback(({ from, loads }: { from: string; loads: number[] }) => {
    set((previous) => settle(previous, from, '2027-01-01', loads, 10))
  }, [])
  const retry = useGardenSettlement(g, send, '2027-01-01', 1, 10, 'Asia/Seoul', tasks, true, 0)
  return createElement('button', { onClick: retry }, g.next + ' ' + g.dew + (retry ? ' retry' : ''))
}
async function render() {
  setCurrentUserId(1)
  root = createRoot(win.document.body.appendChild(win.document.createElement('div')))
  await act(async () => root.render(createElement(Fixture)))
}
afterEach(async () => {
  await act(async () => root.unmount())
  win.document.body.replaceChildren()
  globalThis.fetch = original
})
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

test('failed calendar read leaves the day unsettled until retry succeeds', async () => {
  globalThis.fetch = async () => new Response(null, { status: 503 })
  await render()
  assert.equal(win.document.body.textContent, '2026-12-31 0 retry')
  globalThis.fetch = async () => reply()
  await act(async () => win.document.querySelector('button')!.click())
  assert.equal(win.document.body.textContent, '2027-01-01 10')
})
for (const nextUser of [null, 2])
  test('late response after logout or user change: ' + nextUser, async () => {
    const pending = deferredResponse()
    globalThis.fetch = () => pending.promise
    await render()
    setCurrentUserId(nextUser)
    await act(async () => pending.resolve(reply()))
    assert.equal(win.document.body.textContent, '2026-12-31 0')
  })

test('another device wins a purchase race, the stale client refreshes without resending or importing', async () => {
  const { useGardenAccount } = await vite.ssrLoadModule('/src/garden/useGardenAccount.ts')
  const calls: string[] = []
  let revision = 1
  globalThis.fetch = async (_, init) => {
    calls.push(init?.method ?? 'GET')
    if (init?.method === 'POST') {
      revision++
      return Response.json({}, { status: 409 })
    }
    return Response.json({
      revision,
      limit: 12,
      garden: { ...startGarden('2027-01-01', 12), dew: revision === 1 ? 20 : 10 },
    })
  }
  function Device() {
    const [limit, setLimit] = useState(10)
    const { garden, sync } = useGardenAccount(1, '2027-01-01', undefined, 10, setLimit, true, 0)
    return createElement('button', { onClick: () => sync({ kind: 'buy', item: 'bow' }) }, limit + ' ' + garden.dew)
  }
  setCurrentUserId(1)
  root = createRoot(win.document.body.appendChild(win.document.createElement('div')))
  await act(async () => root.render(createElement(Device)))
  assert.equal(win.document.body.textContent, '12 20')
  await act(async () => win.document.querySelector('button')!.click())
  assert.equal(win.document.body.textContent, '12 10')
  assert.deepEqual(calls, ['GET', 'POST', 'GET'])
})
