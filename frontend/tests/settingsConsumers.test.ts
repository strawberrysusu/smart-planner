import { deferredResponse } from './deferredResponse.ts'
import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: Settings } = await vite.ssrLoadModule('/src/CalendarPreferences.tsx')
const { default: Bell } = await vite.ssrLoadModule('/src/NotificationBell.tsx')
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
const { getSettingsPreferences, updatePreference, resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
const originalFetch = globalThis.fetch
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  resetSettingsPreferencesForTest()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function toggle(label: string) {
  const button = [...doc.querySelectorAll<HTMLButtonElement>('[role=switch]')].find(node =>
    doc.getElementById(node.getAttribute('aria-labelledby')!)?.textContent === label)
  assert.ok(button, label)
  return button
}

test('앱 알림을 끄면 종과 조회가 사라지고, 열던 목록의 늦은 응답도 읽음 처리하지 않는다', async () => {
  const requests: string[] = []
  const pending = deferredResponse()
  globalThis.fetch = async (url, options) => {
    requests.push(`${options?.method} ${url}`)
    if (requests.length === 2) return pending.promise
    return Response.json({ unreadCount: 1, items: [] })
  }
  updatePreference('appNotifications', false)
  await act(async () => root.render(createElement('div', null, createElement(Settings), createElement(Bell))))
  assert.equal(requests.length, 0)
  assert.equal(doc.querySelector('.bell'), null)
  const change = () => act(async () => toggle('앱 알림').click())
  await change()
  assert.ok(doc.querySelector('.bell-badge'))
  await act(async () => doc.querySelector<HTMLButtonElement>('.bell-button')!.click())
  assert.ok(doc.querySelector('#notification-panel'))
  await change()
  assert.equal(doc.querySelector('.bell'), null)
  await act(async () => {
    doc.dispatchEvent(new win.Event('visibilitychange'))
    pending.resolve(Response.json({ unreadCount: 1, items: [{ id: 2, read: false }] }))
  })
  assert.deepEqual(requests, ['GET /api/notifications', 'GET /api/notifications'])
  await change()
  assert.equal(requests.length, 3)
  assert.equal(doc.querySelector('#notification-panel'), null)
})

test('지도 앱 선택은 숨기고 기존 설정은 유지한다', async () => {
  updatePreference('defaultMapApp', 'naver')
  await act(async () => root.render(createElement(Settings)))
  assert.doesNotMatch(doc.body.textContent, /기본 지도 앱|네이버 지도/)
  assert.equal(getSettingsPreferences().defaultMapApp, 'naver')
})

test('로그인 전에는 요약 설정을 바꿀 수 없다', async () => {
  await act(async () => root.render(createElement(Settings)))
  const summary = toggle('하루 일정 요약')
  assert.equal(summary.disabled, true)
  await act(async () => summary.click())
  assert.equal(summary.getAttribute('aria-checked'), 'false')
  assert.equal(win.localStorage.getItem('smart-planner:settings:v1'), null)
})

test('새 일정에는 최근 개인 제목만 중복 없이 추천하고, 끄거나 개인 목록을 벗어나면 초안만 남는다', async () => {
  const schedules = [{ id: 1, title: '이전' }, { id: 2, title: '회의' }, { id: 3, title: ' ' },
    { id: 4, title: ' 회의 ', memo: '숨겨진 메모', address: '숨겨진 주소' }]
  const render = (personalSchedules?: typeof schedules) => act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent: null, personalSchedules, defaultDate: '2026-12-15', defaultTitle: '회',
    categories: [], onClose() {}, onSave() {},
  })))
  await render(schedules)
  const title = doc.querySelector<HTMLInputElement>('#event-title')!
  assert.equal(title.getAttribute('list'), doc.querySelector('datalist')?.id)
  assert.deepEqual([...doc.querySelectorAll('datalist option')].map(o => o.getAttribute('value')), ['회의', '이전'])
  assert.doesNotMatch(doc.body.innerHTML, /숨겨진/)
  await act(async () => updatePreference('eventAutoComplete', false))
  assert.equal(title.hasAttribute('list'), false)
  assert.equal(doc.querySelector('datalist'), null)
  assert.equal(title.value, '회')
  await act(async () => updatePreference('eventAutoComplete', true))
  assert.ok(doc.querySelector('datalist'))
  await render()
  assert.equal(doc.querySelector('datalist'), null)
  assert.equal(title.value, '회')
})

test('계정별 요약을 전날 21시에서 당일로 변경하고 끌 수 있다', async () => {
  const account = await vite.ssrLoadModule('/src/api.ts')
  account.setCurrentUserId(17)
  let settings = { enabled: true, previousDay: true, minute: 1260 }
  globalThis.fetch = async (url, init) => {
    if (!String(url).endsWith('/notifications/summary')) return Response.json({})
    if (init?.method === 'POST') settings = JSON.parse(String(init.body))
    return Response.json(settings)
  }
  try {
    await act(async () => root.render(createElement(Settings)))
    assert.equal(doc.querySelector<HTMLInputElement>('input[type=time]')!.value, '21:00')
    await act(async () => {
      const day = doc.querySelector('select[aria-label="요약 날짜"]')!
      Object.assign(day, { value: 'same' })
      day.dispatchEvent(new win.Event('change', { bubbles: true }))
    })
    assert.equal(settings.previousDay, false)
    const clock = doc.querySelector<HTMLInputElement>('input[type=time]')!
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(clock, '08:15')
      clock.dispatchEvent(new win.Event('input', { bubbles: true }))
    })
    await act(async () => clock.parentElement!.querySelector<HTMLButtonElement>('button')!.click())
    assert.equal(settings.minute, 495)
    await act(async () => toggle('하루 일정 요약').click())
    assert.equal(settings.enabled, false)
    assert.equal(doc.querySelector('input[type=time]'), null)
  } finally { account.setCurrentUserId(null) }
})
