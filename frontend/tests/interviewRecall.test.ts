import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window } from 'happy-dom'
import { LocalChangeConflict, openPlannerStore } from '../src/plannerStorage.ts'

function account(userId: number) {
  return { userId, key: btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))) }
}

test('암기 단계는 같은 질문 번호여도 계정별로 분리하고 다른 플래너 저장과 순서대로 처리한다', async t => {
  const win = new Window()
  t.after(() => win.happyDOM.close())
  const storage = win.localStorage
  const a = account(1), b = account(2)
  const open = () => openPlannerStore(1, a, storage)
  const { recall, initial, save } = await open()
  await Promise.all([recall.mark(31), save({ ...initial, pinnedMemo: '합성 메모' }), recall.mark(31), recall.mark(9)])
  assert.deepEqual(recall.read(), { 31: 2, 9: 1 })
  assert.equal(storage.length, 1)
  assert.doesNotMatch(storage.getItem(storage.key(0)!)!, /interviewRecall|합성 메모/)
  const other = await openPlannerStore(2, b, storage)
  assert.deepEqual(other.recall.read(), {})
  await other.recall.mark(31)
  const reopened = await open()
  assert.equal(reopened.initial.pinnedMemo, '합성 메모')
  assert.deepEqual(reopened.recall.read(), { 31: 2, 9: 1 })
  await reopened.recall.retain([10, 31])
  assert.deepEqual((await open()).recall.read(), { 31: 2 })
  await reopened.recall.mark(31)
  assert.deepEqual((await open()).recall.read(), {})
  assert.deepEqual((await openPlannerStore(2, b, storage)).recall.read(), { 31: 1 })
})

test('용량 부족·다른 탭 충돌·복호화 실패 때 암기 원본을 덮어쓰지 않는다', async t => {
  const win = new Window()
  t.after(() => win.happyDOM.close())
  const storage = win.localStorage
  const a = account(1)
  const open = () => openPlannerStore(1, a, storage)
  const { recall } = await open()
  await recall.mark(1, 2)
  const stale = await open()
  const name = storage.key(0)!
  const before = storage.getItem(name)
  const block = t.mock.method(storage, 'setItem', () => { throw new Error('quota') })
  await assert.rejects(recall.mark(1), /quota/)
  assert.deepEqual(recall.read(), { 1: 2 })
  assert.equal(storage.getItem(name), before)
  block.mock.restore()
  await recall.mark(1, 1)
  await assert.rejects(stale.recall.retain([]), LocalChangeConflict)
  assert.deepEqual((await open()).recall.read(), { 1: 1 })
  storage.setItem(name, 'invalid!')
  await assert.rejects(open())
  assert.equal(storage.getItem(name), 'invalid!')
})

test('필터 적용 중에도 열린 연습은 유지하고 평가와 건너뛰기를 구분한다', async t => {
  const win = new Window({ url: 'http://localhost/' })
  const doc = win.document
  Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
  const { act, createElement } = await import('react')
  const { createRoot } = await import('react-dom/client')
  const { createServer } = await import('vite')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  t.after(async () => {
    await act(async () => root.unmount())
    await vite.close()
    await win.happyDOM.close()
  })
  const { default: Page } = await vite.ssrLoadModule('/src/InterviewPage.tsx')
  const { RecallContext } = await vite.ssrLoadModule('/src/plannerStorage.ts')
  const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
  setCurrentUserId(1)
  const { recall } = await openPlannerStore(1, account(1), win.localStorage)
  const questions = [1, 2].map(id => ({ id, question: `합성 질문 ${id}`, answer: '', answerRevision: 0, practiceCount: 0, lastPracticedOn: null }))
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url.endsWith('/practice')
    ? { ...questions[0], practiceCount: 1 } : { ready: true, questions, limit: 50, questionMax: 100, answerMax: 2000 }))
  await act(async () => root.render(createElement(RecallContext.Provider, { value: recall }, createElement(Page, { onBack() {} }))))
  const click = (selector: string) => act(async () => {
    doc.querySelector<import('happy-dom').HTMLButtonElement>(selector)!.click()
    await recall.retain([1, 2])
  })
  await click('.recall-mark')
  await click('.recall-options button:last-child')
  assert.equal(doc.querySelectorAll('.question-button').length, 1)
  await click('.question-button')
  await click('.practice-timer .btn-primary')
  await click('.open .recall-mark')
  assert.equal(doc.querySelector('progress')?.getAttribute('value'), '1')
  assert.ok(doc.querySelector('.answer-form[hidden]'))
  await click('.practice-timer .btn-primary')
  await click('.practice-timer .recall-options button:last-child')
  assert.equal(recall.read()[1], 2)
  await click('.practice-timer .btn-primary')
  await click('.practice-timer .btn-primary')
  await click('.practice-timer .recall-options button:nth-of-type(3)')
  assert.equal(recall.read()[1], undefined)
  await click('.question-button')
  assert.equal(doc.querySelectorAll('.question-button').length, 0)
})
