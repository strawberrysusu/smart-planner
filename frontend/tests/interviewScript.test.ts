import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('연습 중에는 저장한 답변만 대본으로 보여 주고 기기에는 표시 여부만 남긴다', async (t) => {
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
  const { default: Practice } = await vite.ssrLoadModule('/src/InterviewPractice.tsx')
  const render = (id: number, answer: string) => act(async () => root.render(createElement(Practice, {
    key: id, question: { id, question: '도서관 이용 방법은?', answer, answerRevision: 1 },
    answerMax: 2000, onDirtyChange() {}, onPracticingChange() {},
  })))
  const answer = '책을 검색합니다.\n\n위치를 확인합니다.'
  await render(1, answer)
  const toggle = () => doc.querySelector<HTMLButtonElement>('.script-toggle')!
  const script = () => doc.querySelector('.practice-script')?.textContent
  assert.equal(toggle().getAttribute('aria-pressed'), 'false')
  assert.equal(script(), undefined)
  await act(async () => doc.querySelector<HTMLButtonElement>('.practice-timer .btn-primary')!.click())
  await act(async () => toggle().click())
  assert.equal(toggle().getAttribute('aria-pressed'), 'true')
  assert.equal(script(), answer)
  assert.ok(doc.querySelector('.answer-form[hidden]'))
  const saved = JSON.parse(win.localStorage.getItem('smart-planner:settings:v1')!)
  assert.equal(saved.showPracticeScript, true)
  assert.ok(!JSON.stringify(saved).includes('검색합니다'))
  await render(2, '')
  assert.equal(script(), '저장된 답변이 없어요')
  await act(async () => toggle().click())
  assert.equal(script(), undefined)
})
