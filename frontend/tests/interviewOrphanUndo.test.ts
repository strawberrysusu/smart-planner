import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement, type HTMLTextAreaElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: InterviewPage } = await vite.ssrLoadModule('/src/InterviewPage.tsx')
const { loadDraft, saveDraft, ANSWER_DRAFT, ORPHAN_DRAFT } = await vite.ssrLoadModule('/src/drafts.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const realFetch = globalThis.fetch
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  globalThis.fetch = realFetch
  doc.querySelector<HTMLButtonElement>('.planner-trash-undo button:last-child')?.click()
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

test('질문을 지울 때 남긴 글 버리기는 바로 지우고 실행취소로 되살린다', async () => {
  setCurrentUserId(1)
  saveDraft(ORPHAN_DRAFT, 1, 'orphan-1', { question: '이전 질문', text: '남겨 둔 답' })
  globalThis.fetch = async (input) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/interview') return Response.json({
      ready: true, questions: [], limit: 10, questionMax: 100, answerMax: 500,
    })
    return new Response(null, { status: 404 })
  }
  await act(async () => root.render(createElement(InterviewPage, { onBack() {} })))
  assert.equal(doc.querySelector('.orphan')?.textContent?.includes('남겨 둔 답'), true)
  const discard = [...doc.querySelectorAll<HTMLButtonElement>('button')].find(button => button.textContent === '버리기')!
  assert.ok(discard)
  await act(async () => discard.click())
  assert.equal(doc.querySelector('.orphan'), null)
  assert.equal(loadDraft(ORPHAN_DRAFT, 1, 'orphan-1'), null)
  const toast = doc.querySelector<HTMLElement>('.planner-trash-undo')!
  assert.match(toast.textContent ?? '', /저장하지 못한 글을 버렸어요/)
  await act(async () => toast.querySelector<HTMLButtonElement>('button')!.click())
  assert.ok(doc.querySelector('.orphan'))
  assert.deepEqual(loadDraft(ORPHAN_DRAFT, 1, 'orphan-1'), { question: '이전 질문', text: '남겨 둔 답' })
  assert.match(toast.textContent ?? '', /저장하지 못한 글을 되살렸어요/)
})

test('저장하지 않은 답은 취소하면 남고 버리기를 고르면 초안까지 지운다', async () => {
  setCurrentUserId(1)
  const question = { id: 5, question: '자기소개', answer: '', answerRevision: 0, practiceCount: 0, lastPracticedOn: null }
  globalThis.fetch = async () => Response.json({ ready: true, questions: [question], limit: 10, questionMax: 100, answerMax: 500 })
  saveDraft(ANSWER_DRAFT, 1, 5, { text: '쓰던 답', revision: 0, question: '자기소개', unsaved: null, edited: true })
  await act(async () => root.render(createElement(InterviewPage, { key: 'answer', onBack() {} })))
  const row = () => doc.querySelector<HTMLButtonElement>('.question-button')!
  const press = (label: string) => act(async () => {
    [...doc.querySelectorAll<HTMLButtonElement>('dialog button, [role=alertdialog] button, [role=dialog] button')].find(b => b.textContent === label)!.click()
  })
  assert.match(row().textContent, /저장하지 않은 글 있음/)
  await act(async () => row().click())
  assert.equal(doc.querySelector<HTMLTextAreaElement>('.answer-form textarea')!.value, '쓰던 답')
  await act(async () => row().click())
  await press('취소')
  assert.ok(loadDraft(ANSWER_DRAFT, 1, 5))
  await act(async () => row().click())
  await press('버리기')
  assert.equal(row().getAttribute('aria-expanded'), 'false')
  assert.equal(loadDraft(ANSWER_DRAFT, 1, 5), null)
  assert.doesNotMatch(row().textContent, /저장하지 않은 글 있음/)
  await act(async () => row().click())
  assert.equal(doc.querySelector<HTMLTextAreaElement>('.answer-form textarea')!.value, '')
})
