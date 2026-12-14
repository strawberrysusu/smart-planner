import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { addDays, koreanDate, todayKey } from '../src/dates.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LoginPreview } = await server.ssrLoadModule('/src/LoginPreview.tsx')
let root: ReturnType<typeof createRoot>
beforeEach(async () => {
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(LoginPreview)))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await server.close(); await win.happyDOM.close() })

const button = (name: string) => [...doc.querySelectorAll('button')].find(b => (b.getAttribute('aria-label') || b.textContent) === name)!
const click = async (name: string) => act(async () => button(name).click())
const selected = () => doc.querySelector('button[aria-pressed="true"]')!
const task = () => doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=checkbox]')!
const events = () => doc.querySelectorAll('li')

async function enterTitle(value: string) {
  const input = doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
}

test('미리보기: 예시 일정 두 건과 할 일 한 건, 접기 상태와 대상 연결', async () => {
  const toggle = button('예시 일정 보기')
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  const panel = doc.getElementById(toggle.getAttribute('aria-controls')!) as import('happy-dom').HTMLElement
  await click('예시 일정 보기')
  assert.equal(panel.dataset.expanded, 'true')
  assert.equal(events().length, 2)
  assert.equal(doc.querySelectorAll('input[type=checkbox]').length, 1)
  assert.ok(task().disabled)
  await click('예시 일정 접기')
  assert.equal(panel.dataset.expanded, 'false')
})

test('방향키로 이동한 날짜에만 일정 추가, 월 이동 후 재조회 및 삭제', async () => {
  await click('게스트로 체험하기')
  assert.equal(doc.activeElement, selected())
  await act(async () => {
    selected().dispatchEvent(new win.KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
  })
  const tomorrow = koreanDate(addDays(todayKey(), 1))
  assert.equal(selected().getAttribute('aria-label'), tomorrow)
  assert.equal(doc.activeElement, selected())
  assert.equal(events().length, 0)
  await enterTitle('   ')
  assert.ok(button('일정 추가').disabled)
  await enterTitle('  서점 방문  ')
  await click('일정 추가')
  assert.equal(events().length, 1)
  await click('다음 달')
  assert.equal(events().length, 0)
  await click('이전 달')
  await click(`${tomorrow}, 일정 1건`)
  await click('서점 방문 삭제')
  assert.equal(events().length, 0)
  assert.equal(doc.activeElement, doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]'))
  await click('오늘')
  assert.equal(events().length, 2)
})

test('게스트 종료 시 변경한 예시 일정, 할 일 체크와 입력값을 모두 폐기', async () => {
  await click('게스트로 체험하기')
  await act(async () => task().click())
  assert.ok(task().checked)
  await click('팀 주간 회의 삭제')
  await enterTitle('임시 일정')
  await click('일정 추가')
  assert.ok(button('임시 일정 삭제'))
  await enterTitle('미완성 입력')
  await click('체험 종료')
  assert.ok(task().disabled)
  assert.equal(task().checked, false)
  assert.ok(doc.body.textContent.includes('팀 주간 회의'))
  await click('게스트로 체험하기')
  assert.equal(task().checked, false)
  assert.equal(doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]')!.value, '')
  assert.equal(events().length, 2)
  assert.ok(!doc.body.textContent.includes('임시 일정'))
  assert.equal(win.localStorage.length, 0)
  assert.equal(win.sessionStorage.length, 0)
})
