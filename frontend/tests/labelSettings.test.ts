import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLElement, type HTMLInputElement, type HTMLSelectElement } from 'happy-dom'
import { createServer } from 'vite'
import type { LabelList, LabelSetting } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LabelSettings } = await vite.ssrLoadModule('/src/LabelSettings.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

const custom = { id: 7, name: '야간 당직', color: 'purple', dayCount: 3, spoonReward: 2, spoonMin: 1, spoonMax: 5 }
const other = { id: 9, name: '기타', color: 'blue', dayCount: 1, spoonReward: 2, spoonMin: 1, spoonMax: 5 }
const shared = { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 }
let sequence = 0
function render(labels: LabelSetting[], sharedLabel: LabelSetting = shared) {
  root.render(createElement(LabelSettings, {
    labels, other: sharedLabel, limit: 2, nameMax: 10,
    nextSeq: () => ++sequence,
    onChange: (_seq: number, updated: LabelList) => render(updated.labels, updated.other),
    onStale: async () => null,
  }))
}
const button = (name: string) => doc.querySelector<HTMLButtonElement>(`button[aria-label="${name}"]`)!

test('빈 목록, 한도 미만, 한도 도달 모두 생성 폼 없이 날짜별 기타 안내를 보여 준다', async () => {
  for (const labels of [[], [custom], [custom, other]]) {
    await act(async () => render(labels))
    assert.equal(doc.querySelector('form, input'), null)
    assert.doesNotMatch(doc.body.textContent, /새 라벨|만들|추가|생성/)
    assert.match(doc.body.textContent, /캘린더.*기타.*날짜별.*이름.*색상/)
    assert.deepEqual([...doc.querySelectorAll('.tag')].map(tag => tag.textContent), [...labels, ...(labels.includes(other) ? [] : [shared])].map(label => label.name))
  }
})

test('기존 사용자 라벨의 이름·색을 바꾸고 순서를 옮긴 뒤 삭제해도 기존 기타 라벨은 남는다', async t => {
  const edited = { ...custom, name: '당직', color: 'green' }
  const replies = [[edited, other], [other, edited], [other]]
  const requests: unknown[] = []
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    requests.push([init.method, url, init.body ? JSON.parse(String(init.body)) : null])
    return Response.json({ labels: replies.shift(), other: shared, limit: 2 })
  })
  await act(async () => render([custom, other]))
  await act(async () => button('야간 당직 고치기').click())
  const input = doc.querySelector<HTMLInputElement>('input[type=text]')!
  assert.equal(input.value, custom.name)
  assert.ok(doc.querySelector<HTMLInputElement>('input[value=purple]')!.checked)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, edited.name)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
    doc.querySelector<HTMLInputElement>('input[value=green]')!.click()
  })
  await act(async () => doc.querySelector<HTMLButtonElement>('button[type=submit]')!.click())
  assert.equal(doc.querySelector('form'), null)
  await act(async () => button('당직 아래로').click())
  assert.ok(button('당직 아래로').disabled)
  assert.ok(button('기타 위로').disabled)
  await act(async () => button('당직 지우기').click())
  const dialog = doc.querySelector<HTMLElement>('[role=alertdialog]')!
  assert.ok(dialog)
  assert.match(dialog.textContent!, /당직.*\n.*날짜 3개/)
  await act(async () => dialog.querySelector<HTMLButtonElement>('button[data-action=confirm]')!.click())
  assert.deepEqual(requests, [
    ['PUT', '/api/labels/7', { name: '당직', color: 'green', previousName: '야간 당직', previousColor: 'purple' }],
    ['PUT', '/api/labels/order', { ids: [9, 7], previousIds: [7, 9] }],
    ['DELETE', '/api/labels/7?dayCount=3', null],
  ])
  assert.equal(doc.querySelectorAll('li').length, 1)
  assert.ok(button('기타 고치기'))
})

test('라벨의 보상 스푼은 범위 안에서만 고르고, 고르면 바로 저장한다', async t => {
  const requests: unknown[] = []
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    requests.push([init.method, url, JSON.parse(String(init.body))])
    return Response.json({ labels: [{ ...custom, spoonReward: 4 }, other], other: shared, limit: 2 })
  })
  await act(async () => render([custom, other]))
  const select = doc.querySelector<HTMLSelectElement>('select[aria-label="야간 당직 완료 보상"]')!
  assert.deepEqual([...select.options].map(option => option.value), ['1', '2', '3', '4', '5'])
  await act(async () => {
    select.value = '4'
    select.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.deepEqual(requests, [['PUT', '/api/labels/7/spoon', { reward: 4 }]])
  assert.equal(select.value, '4')
})

test("'기타' 보상도 고를 수 있고, 이름이 '기타'인 내 라벨이 있으면 한 줄만 보여 준다", async t => {
  const requests: unknown[] = []
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    requests.push([init.method, url, JSON.parse(String(init.body))])
    return Response.json({ labels: [custom], other: { ...shared, spoonReward: 5 }, limit: 2 })
  })
  const selects = () => doc.querySelectorAll<HTMLSelectElement>('select[aria-label="기타 완료 보상"]')
  await act(async () => render([custom, other]))
  assert.equal(selects().length, 1)
  await act(async () => render([custom]))
  assert.equal(selects().length, 1)
  assert.equal(button('기타 지우기'), null)
  await act(async () => {
    selects()[0].value = '5'
    selects()[0].dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.deepEqual(requests, [['PUT', '/api/labels/-1/spoon', { reward: 5 }]])
  assert.equal(selects()[0].value, '5')
})

test('물음표는 보상 스푼 설명과 이어져 있다', async () => {
  await act(async () => render([custom]))
  const help = button('보상 이슬 설명')
  assert.equal(help.textContent, '?')
  assert.match(doc.getElementById(help.getAttribute('aria-describedby')!)!.textContent, /중요한 일정.*일주일에 최대 50이슬/)
})
