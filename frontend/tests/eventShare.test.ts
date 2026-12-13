// 실제 공유 창이나 시스템 클립보드를 쓰지 않고, 브라우저에 전달될 값과 호출 횟수만 확인해요.
import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLInputElement, type HTMLTextAreaElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { copyEventText, eventText } from '../src/ui/utils/eventShare.ts'

const event: CalendarEvent = {
  id: 's-780', title: '연말 모임', date: '2026-12-31', startTime: '15:00', endTime: '17:00',
  layer: 'collab', spoons: 3, icon: 'event', address: '  시청 앞  ', meetingUrl: 'https://example.org/private',
  notes: '계정 메모', legacyLocalNote: '옛 메모', memoShared: true, members: ['팀원 이름'],
  calendarId: '비공개 라벨 번호', customLabelName: '비공개 라벨 이름', colorLabel: 'teal-label',
}
const basic = '연말 모임\n2026-12-31 15:00 ~ 17:00'
const withPlace = basic + '\n장소: 시청 앞'

test('제목과 기간만 포함하며 명시적으로 고른 장소 외의 정보는 공개하지 않는다', () => {
  assert.equal(eventText(event), basic)
  assert.equal(eventText(event, true), withPlace)
  assert.equal(eventText({ ...event, address: '   ' }, true), basic)
  assert.equal(eventText({ ...event, address: undefined }, true), basic)
})

test('종일, 연말 야간, 자정 종료, 기간, 종료 미정을 원본 날짜와 시각으로 표시한다', () => {
  const when = (patch: Partial<CalendarEvent>) => eventText({ ...event, ...patch }).split('\n')[1]
  assert.equal(when({ isAllDay: true }), '2026-12-31 · 종일')
  assert.equal(when({ isAllDay: true, endDate: '2027-01-04' }), '2026-12-31 ~ 2027-01-04 · 종일')
  assert.equal(when({ endTime: '06:15' }), '2026-12-31 15:00 ~ 2027-01-01 06:15')
  assert.equal(when({ sourceEndTime: '00:00' }), '2026-12-31 15:00 ~ 2027-01-01 00:00')
  assert.equal(when({ endDate: '2027-01-04', sourceEndTime: '07:00' }), '2026-12-31 15:00 ~ 2027-01-04 07:00')
  assert.equal(when({ sourceEndTime: null, startTime: '23:58', endTime: '23:55' }), '2026-12-31 23:58 (종료 미정)')
})

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { EventShareDialog } = await vite.ssrLoadModule('/src/ui/components/EventShareDialog.tsx')
const browser = Object.getOwnPropertyDescriptor(globalThis, 'navigator')
const shared: unknown[] = [], copied: string[] = [], notices: string[] = []
let closed = 0
let root: ReturnType<typeof createRoot>
function mockBrowser(overrides: object = {}) {
  Object.defineProperty(globalThis, 'navigator', { configurable: true, value: {
    share: async (data: unknown) => { shared.push(data) },
    clipboard: { writeText: async (text: string) => { copied.push(text) } }, ...overrides,
  } })
}
beforeEach(() => {
  mockBrowser()
  closed = shared.length = copied.length = notices.length = 0
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  if (browser) Object.defineProperty(globalThis, 'navigator', browser)
  else Reflect.deleteProperty(globalThis, 'navigator')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function render(mode = 'share', item = event) {
  return act(async () => root.render(createElement(EventShareDialog, {
    mode, event: item, onNotice: (message: string) => notices.push(message), onClose: () => { closed++; root.render(null) },
  })))
}
const box = () => doc.querySelector<HTMLTextAreaElement>('textarea')!
const address = () => doc.querySelector<HTMLInputElement>('input[type=checkbox]')!
const button = (name: string) => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === name)
const click = (name: string) => act(async () => button(name)!.click())
function checkSelected() {
  assert.ok(doc.activeElement === box())
  assert.equal(box().selectionStart, 0)
  assert.equal(box().selectionEnd, box().value.length)
}

test('클립보드 미지원, 쓰기 거부는 false이며 성공 시만 true이다', async () => {
  mockBrowser({ clipboard: undefined })
  assert.equal(await copyEventText(basic), false)
  mockBrowser({ clipboard: { writeText: async () => { throw new Error('denied') } } })
  assert.equal(await copyEventText(basic), false)
  mockBrowser()
  assert.equal(await copyEventText(basic), true)
  assert.deepEqual(copied, [basic])
})

test('공유하기를 클릭한 때에만 미리보기 그대로 공유하고, 장소 동의는 다른 일정으로 넘어가지 않는다', async () => {
  await render()
  assert.ok(doc.querySelector('dialog[open]'))
  assert.ok(doc.activeElement === button('닫기'))
  assert.equal(box().value, basic)
  assert.equal(address().checked, false)
  await act(async () => address().click())
  assert.equal(box().value, withPlace)
  await render('share', { ...event, id: 's-781' })
  assert.equal(box().value, basic)
  assert.equal(address().checked, false)
  await act(async () => address().click())
  assert.equal(shared.length, 0)
  await click('공유하기')
  assert.deepEqual(shared, [{ text: withPlace }])
  assert.equal(copied.length, 0)
  assert.equal(closed, 1)
})

for (const supported of [true, false]) {
  const environment = supported ? 'Web Share 지원' : 'Web Share 미지원'
  const overrides = supported ? {} : { share: undefined }

  for (const includePlace of [false, true]) {
    test(`${environment}: ${includePlace ? '장소 동의 후' : '기본 상태에서'} 공유 없이 미리보기만 복사한다`, async () => {
      mockBrowser(overrides)
      await render()
      assert.equal(Boolean(button('공유하기')), supported)
      if (!supported) assert.match(doc.body.textContent, /직접 선택/)
      assert.equal(button('내용 복사')!.disabled, false)
      assert.equal(address().checked, false)
      if (includePlace) await act(async () => address().click())
      const preview = box().value
      assert.equal(preview, includePlace ? withPlace : basic)
      assert.equal(copied.length, 0)
      await click('내용 복사')
      assert.deepEqual(copied, [preview])
      assert.equal(shared.length, 0)
      assert.equal(notices.length, 1)
      assert.equal(closed, 1)
    })
  }

  test(`${environment}: 복사 거부 시 직접 선택으로 전환하고 장소 동의 해제도 반영한다`, async () => {
    mockBrowser({ ...overrides, clipboard: { writeText: async () => { throw new Error('denied') } } })
    await render()
    await act(async () => address().click())
    await click('내용 복사')
    assert.equal(box().value, withPlace)
    checkSelected()
    assert.match(doc.body.textContent, /자동 복사가 안 돼요/)
    assert.equal(Boolean(button('공유하기')), supported)
    await act(async () => address().click())
    await click('전체 선택')
    assert.equal(box().value, basic)
    checkSelected()
    assert.equal(shared.length + notices.length + closed, 0)
  })
}

test('공유 취소는 조용히 처리하고, 실패해도 자동 복사하지 않으며 복사 거부 시 직접 선택한다', async () => {
  mockBrowser({ share: async () => { throw new DOMException('취소', 'AbortError') } })
  await render()
  await click('공유하기')
  assert.doesNotMatch(doc.body.textContent, /못했어요/)
  mockBrowser({ share: async () => { throw new Error('denied') } })
  await click('공유하기')
  assert.match(doc.body.textContent, /직접 선택/)
  assert.equal(copied.length, 0)
  mockBrowser({ clipboard: undefined })
  await click('내용 복사')
  checkSelected()
  assert.equal(notices.length, 0)
  assert.equal(closed, 0)
})

test('copyText는 장소나 공유 버튼 없이 수동 선택만 제공하며 Esc로 포커스를 돌려준다', async () => {
  const opener = doc.createElement('button')
  doc.body.appendChild(opener)
  opener.focus()
  await render('copyText')
  assert.equal(box().value, basic)
  assert.equal(address(), null)
  assert.equal(button('공유하기'), undefined)
  checkSelected()
  await click('전체 선택')
  checkSelected()
  assert.equal(shared.length + copied.length, 0)
  await act(async () => { box().dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, key: 'Escape' })) })
  assert.equal(closed, 1)
  assert.ok(doc.activeElement === opener)
})

test('공유 대기 중에는 중복 요청을 막고 늦은 완료가 새 창을 닫지 않는다', async () => {
  let resolve!: () => void
  const pending = new Promise<void>(done => { resolve = done })
  mockBrowser({ share: (data: unknown) => { shared.push(data); return pending } })
  await render()
  await click('공유하기')
  assert.equal(button('공유하기')!.disabled, true)
  assert.equal(address().disabled, true)
  assert.deepEqual(shared, [{ text: basic }])
  await click('닫기')
  await render('share', { ...event, id: 's-782', address: '' })
  await act(async () => resolve())
  assert.equal(closed, 1)
  assert.ok(doc.querySelector('dialog[open]'))
  assert.equal(address(), null)
  assert.equal(button('공유하기')!.disabled, false)
})
