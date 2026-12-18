import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('선택한 질문은 1분으로 열리고 시간을 바꿔 연습해도 전문이 남는다', async (t) => {
  const win = new Window({ url: 'http://localhost/' })
  const doc = win.document
  Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  t.after(async () => {
    await act(async () => root.unmount())
    await vite.close()
    await win.happyDOM.close()
  })
  const { default: InterviewPage } = await vite.ssrLoadModule('/src/InterviewPage.tsx')
  const long = '가'.repeat(99) + '?'
  const questions = ['소개해 주세요.', long].map((question, id) => ({
    id: id + 1, question, answer: '', answerRevision: 0, practiceCount: 0, lastPracticedOn: null,
  }))
  t.mock.method(globalThis, 'fetch', async () => Response.json({
    ready: true, questions, limit: 50, questionMax: 100, answerMax: 2000,
  }))
  await act(async () => root.render(createElement(InterviewPage, { onBack() {} })))
  const buttons = doc.querySelectorAll<HTMLButtonElement>('.question-button')
  await act(async () => buttons[0].click())
  assert.equal(doc.querySelector<HTMLInputElement>('input:checked')?.value, '60')
  assert.equal(doc.querySelector('.clock')?.textContent, '1:00')
  await act(async () => buttons[1].click())
  const title = () => doc.querySelector('[aria-expanded="true"] .question-text')?.textContent
  assert.equal(title(), `2. ${long}`)
  await act(async () => doc.querySelector<HTMLInputElement>('input[value="90"]')!.click())
  await act(async () => doc.querySelector<HTMLButtonElement>('.practice-timer .btn-primary')!.click())
  assert.equal(doc.querySelector('.clock')?.textContent, '1:30')
  assert.ok(doc.querySelector('.answer-form[hidden]'))
  assert.equal(title(), `2. ${long}`)
  await act(async () => doc.querySelector<HTMLButtonElement>('.practice-timer .btn-secondary')!.click())
  assert.equal(doc.querySelector<HTMLInputElement>('input:checked')?.value, '90')
})
