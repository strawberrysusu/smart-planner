import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { setTimeout as wait } from 'node:timers/promises'
import { Window } from 'happy-dom'
import { act, createElement, useLayoutEffect } from 'react'
import type { LocalPlanner, PlannerStore } from '../src/plannerStorage.ts'
import { createServer } from 'vite'

function deferredSave() {
  let resolve!: () => void
  let reject!: (reason: Error) => void
  const promise = new Promise<void>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

const win = new Window({ url: 'http://localhost/' })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { useMemoAutosave } = await vite.ssrLoadModule('/src/useMemoAutosave.ts')
const { initialPlanner, openPlannerStore } = await vite.ssrLoadModule('/src/plannerStorage.ts') as typeof import('../src/plannerStorage.ts')
let root: ReturnType<typeof createRoot>
let memo: ReturnType<typeof useMemoAutosave>
const initial = { ...initialPlanner(), pinnedMemo: '원본' }
function Harness({ store, open, fields }: { store: PlannerStore | null; open: boolean; fields: LocalPlanner }) {
  const value = useMemoAutosave(store, fields, open)
  useLayoutEffect(() => { memo = value })
  return null
}
function render(store: PlannerStore | null, open = true, fields = store?.initial ?? initial, key = 1) {
  return act(async () => root.render(createElement(Harness, { key, store, open, fields })))
}
const edit = (value: string) => act(async () => memo.onSavePinnedMemo(value))
const warn = () => !win.dispatchEvent(new win.Event('beforeunload', { cancelable: true }))
beforeEach(() => { root = createRoot(win.document.createElement('div')) })
afterEach(async () => {
  await act(async () => root.unmount())
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

test('입력은 즉시 보이고 마지막 원문만 저장하며 완료 전에는 성공으로 표시하지 않는다', async () => {
  const writes: LocalPlanner[] = []
  const pending = deferredSave()
  const store = { initial, async save(data: LocalPlanner) {
    writes.push(data)
    if (writes.length > 1) await pending.promise
  } }
  await render(store)
  assert.equal(memo.memoStatus, undefined)
  await edit('ㅎ')
  await edit('하')
  await edit('  한글\n메모  ')
  assert.equal(memo.pinnedMemo, '  한글\n메모  ')
  assert.equal(writes.length, 1)
  await act(async () => wait(530))
  assert.deepEqual(writes.map(data => data.pinnedMemo), ['원본', '  한글\n메모  '])
  assert.equal(memo.memoStatus, 'saving')
  assert.equal(warn(), true)
  await act(async () => pending.resolve())
  assert.equal(memo.memoStatus, 'saved')
  assert.equal(warn(), false)
  assert.equal(initial.pinnedMemo, '원본')
})

test('패널 닫기와 설정 변경은 최신 메모를 함께 저장하고 이전 응답은 다음 입력을 확정하지 않는다', async () => {
  const writes: LocalPlanner[] = []
  const first = deferredSave()
  const second = deferredSave()
  const store = { initial, async save(data: LocalPlanner) {
    writes.push(data)
    if (writes.length === 2) await first.promise
    if (writes.length === 3) await second.promise
  } }
  await render(store)
  await edit('중간')
  await render(store, false)
  assert.equal(writes[1].pinnedMemo, '중간')
  await render(store)
  await edit('')
  await act(async () => first.resolve())
  assert.equal(memo.memoStatus, 'saving')
  assert.equal(memo.localSavePending.current, true)
  await render(store, true, { ...initial, showHolidays: false })
  assert.deepEqual(writes[2], { ...initial, showHolidays: false, pinnedMemo: '' })
  await act(async () => second.reject(Error('용량 부족')))
  assert.equal(memo.memoStatus, 'failed')
  assert.equal(memo.saveFailure, 'storage')
  assert.equal(memo.pinnedMemo, '')
  assert.equal(warn(), true)
  await act(async () => memo.onRetryMemo())
  assert.deepEqual(writes[3], writes[2])
  assert.equal(memo.memoStatus, 'saved')
  assert.equal(memo.saveFailure, undefined)
  assert.equal(warn(), false)
})

test('저장소가 열리지 않으면 저장 완료를 표시하지 않고 초안 이탈을 경고한다', async () => {
  await render(null)
  assert.equal(warn(), false)
  await edit('내 글')
  await act(async () => memo.onRetryMemo())
  assert.equal(memo.memoStatus, 'failed')
  assert.equal(memo.pinnedMemo, '내 글')
  assert.equal(warn(), true)
  await edit('')
  assert.equal(warn(), false)
})

test('계정 교체 시 남은 입력은 이전 저장소에만 전달하고 늦은 실패가 새 계정에 나타나지 않는다', async () => {
  const pending = deferredSave()
  const a: string[] = [], b: string[] = []
  await render({ initial, async save(data) {
    a.push(data.pinnedMemo)
    if (a.length > 1) await pending.promise
  } })
  await edit('개인 초안')
  const other = { ...initial, pinnedMemo: '다른 회원' }
  await render({ initial: other, async save(data) { b.push(data.pinnedMemo) } }, true, other, 2)
  await act(async () => pending.reject(Error('늦은 실패')))
  assert.deepEqual(a, ['원본', '개인 초안'])
  assert.deepEqual(b, ['다른 회원'])
  assert.equal(memo.pinnedMemo, '다른 회원')
  assert.equal(memo.memoStatus, undefined)
  assert.equal(memo.saveFailure, undefined)
  assert.equal(warn(), false)
})

test('다른 탭이 저장한 암호문은 닫기와 재시도에도 보존하고 이 탭의 편집값은 유지한다', async () => {
  const key = { userId: 1, key: btoa('a'.repeat(32)) }
  const open = () => openPlannerStore(1, key, win.localStorage)
  const current = await open()
  const other = await open()
  await render(current)
  await other.save(initial)
  const raw = win.localStorage.getItem(win.localStorage.key(0)!)
  await edit('충돌한 메모')
  await act(async () => { assert.equal(warn(), true) })
  assert.equal(memo.memoStatus, 'failed')
  assert.equal(memo.saveFailure, 'conflict')
  await act(async () => memo.onRetryMemo())
  assert.equal(memo.memoStatus, 'failed')
  assert.equal(memo.pinnedMemo, '충돌한 메모')
  assert.equal(win.localStorage.length, 1)
  assert.equal(win.localStorage.getItem(win.localStorage.key(0)!), raw)
  assert.equal((await open()).initial.pinnedMemo, '원본')
})

test('실제 저장 공간 부족 시 원본은 남고 재시도하면 삭제한 메모와 최신 할 일이 함께 반영된다', async () => {
  const key = { userId: 7, key: btoa('b'.repeat(32)) }
  let full = false
  const storage = {
    getItem: win.localStorage.getItem.bind(win.localStorage),
    setItem(name: string, value: string) {
      if (full) throw Error('용량 부족')
      win.localStorage.setItem(name, value)
    },
  } as unknown as Storage
  const open = () => openPlannerStore(7, key, storage)
  await (await open()).save(initial)
  const store = await open()
  const writes: Promise<void>[] = []
  const tracked = { initial: store.initial, save(data: LocalPlanner) {
    const write = store.save(data)
    writes.push(write)
    return write
  } }
  await render(tracked)
  await act(async () => { await writes.at(-1) })
  full = true
  await edit('')
  const changed = { ...store.initial, tasks: [], pendingTaskUpload: true }
  await render(tracked, true, changed)
  await act(async () => { await assert.rejects(writes.at(-1)!, /용량 부족/) })
  assert.equal(memo.memoStatus, 'failed')
  assert.deepEqual((await open()).initial, initial)
  full = false
  await act(async () => { memo.onRetryMemo(); await writes.at(-1) })
  assert.equal(memo.memoStatus, 'saved')
  assert.deepEqual((await open()).initial, { ...changed, pinnedMemo: '' })
  assert.equal(win.localStorage.length, 1)
  assert.equal(win.sessionStorage.length, 0)
})
