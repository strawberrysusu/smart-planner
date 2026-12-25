import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { TasksView } = await vite.ssrLoadModule('/src/ui/components/TasksView.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts') as typeof import('../src/api.ts')
after(async () => { await vite.close(); await win.happyDOM.close() })

test('목록과 할 일은 먼저 물어본 뒤에만 지우고, 묻는 사이 계정이 바뀌면 지우지 않는다', async t => {
  setCurrentUserId(1)
  const onDeleteList = t.mock.fn()
  const onDeleteTask = t.mock.fn()
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  t.after(() => act(async () => root.unmount()))
  const task = {
    id: 'a', listId: 'work', title: '보고서', notes: '', layer: 'focus', spoons: 1,
    completed: false, starred: false, subtasks: [], createdAt: 1,
  }
  await act(async () => root.render(createElement(TasksView, {
    taskLists: [{ id: 'work', title: '업무', color: 'primary' }, { id: 'rest', title: '쉼', color: 'tertiary' }],
    tasks: [task, { ...task, id: 'b', archivedAt: 5 }, { ...task, id: 'c', title: '끝낸 일', completed: true, archivedAt: Date.now(), archiveReason: 'completed' }],
    activeListFilter: 'all', onDeleteList, onDeleteTask,
  })))
  const click = (selector: string) => act(async () => {
    const el = doc.querySelector<HTMLButtonElement>(selector)
    assert.ok(el, selector)
    el.click()
  })
  const answer = (action: 'cancel' | 'confirm') => click(`[role=alertdialog] button[data-action=${action}]`)

  await click('button[aria-label="업무 목록 삭제"]')
  assert.match(doc.querySelector('[role=alertdialog]')!.textContent, /할 일 3개도 함께/)
  await answer('cancel')
  assert.equal(onDeleteList.mock.callCount(), 0)
  await click('button[aria-label="업무 목록 삭제"]')
  await answer('confirm')
  assert.deepEqual(onDeleteList.mock.calls.map(call => call.arguments), [['work', 3]])

  await act(async () => [...doc.querySelectorAll('button')].find(b => b.textContent.startsWith('완료됨'))!.click())
  await click('button[aria-label="끝낸 일 삭제"]')
  await answer('cancel')
  assert.equal(onDeleteTask.mock.callCount(), 0)
  await click('button[aria-label="끝낸 일 삭제"]')
  setCurrentUserId(2)
  await answer('confirm')
  assert.equal(onDeleteTask.mock.callCount(), 0)
})
