import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { DayLabelPicker } = await vite.ssrLoadModule('/src/ui/components/DayLabelPicker.tsx')
const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
const { tr } = await vite.ssrLoadModule('/src/i18n.ts')
let root: ReturnType<typeof createRoot>
const picks: unknown[][] = []
const parentKeys: string[] = []
beforeEach(() => {
  picks.length = parentKeys.length = 0
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  await updatePreference('language', 'ko')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function render(dayLabelId: string | null = null, key = '2026-12-16', recentLabelIds?: string[]) {
  const categories = [
    { id: '3', label: '출근', swatchClass: 'work' },
    { id: '8', label: '재택', swatchClass: 'home' },
    { id: '4', label: '휴가', swatchClass: 'vacation' },
    { id: '7', label: '출장', swatchClass: 'trip' },
    { id: '42', isOther: true, label: tr('기타'), swatchClass: 'other' },
  ]
  return act(async () => root.render(createElement('div', { role: 'dialog', onKeyDown: e => parentKeys.push(e.key) },
    createElement(DayLabelPicker, { key, categories, dayLabelId, recentLabelIds,
      day: dayLabelId === '42' || dayLabelId === '-1' ? { date: key, labelId: Number(dayLabelId), customName: '시험', customColor: 'purple' } : undefined,
      onPickLabel: (...args: unknown[]) => picks.push(args),
    }))))
}
function find(selector: string) {
  const el = doc.querySelector<HTMLElement>(selector)
  assert.ok(el, selector)
  return el
}
const trigger = () => find('button[aria-haspopup=dialog]')
const other = () => find('dialog button[aria-expanded]')
const click = (el: HTMLElement) => act(async () => { el.focus(); el.click() })
const key = (key: string, shiftKey = false, isComposing = false) => act(async () => {
  doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { key, shiftKey, isComposing, bubbles: true, cancelable: true }))
})
function closed() {
  assert.equal(trigger().getAttribute('aria-expanded'), 'false')
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.ok(doc.activeElement === trigger())
}

const chips = () => [...doc.querySelectorAll<HTMLElement>('button')].filter(el => !el.closest('[inert]'))

function shortcuts(names: string[]) {
  const buttons = chips()
  assert.ok(buttons.pop() === trigger())
  assert.deepEqual(buttons.map(el => el.getAttribute('aria-label')), names)
  return buttons
}

test('미선택 시 기본 라벨 3개와 더보기, 빠른 선택은 팝업 없이 해당 ID만 전달', async () => {
  await render()
  const buttons = shortcuts(['출근', '재택', '휴가'])
  for (const button of buttons) {
    await click(button)
    assert.equal(doc.querySelector('dialog[open]'), null)
  }
  assert.deepEqual(picks, [['3'], ['8'], ['4']])
})

test('최근 1개는 기본 라벨로 채우고 최근 3개는 전달된 순서로 표시', async () => {
  await render(null, undefined, ['8'])
  shortcuts(['재택', '출근', '휴가'])
  await render(null, undefined, ['7', '4', '3'])
  const [first] = shortcuts(['출장', '휴가', '출근'])
  await click(first)
  assert.deepEqual(picks, [['7']])
  await render('7', undefined, ['7', '4', '3'])
  shortcuts([])
  assert.equal(trigger().getAttribute('aria-label'), '날짜 라벨: 출장')
})

test('최근 목록에서 중복·삭제·기타 ID를 건너뛰고 남은 자리는 기본 순서로 채움', async () => {
  await render(null, undefined, ['42', '7', '7', '999', '-1', '4'])
  shortcuts(['출장', '휴가', '출근'])
})

test('더보기와 선택된 단일 칩에서 선택 및 재선택 시 같은 ID로 한 번씩 전달하고 포커스 복귀', async () => {
  for (const id of [null, '3']) {
    await render(id)
    if (id) {
      shortcuts([])
      assert.match(trigger().textContent, /출근/)
    }
    await click(trigger())
    const dialog = find('dialog[open]')
    assert.equal(dialog.id, trigger().getAttribute('aria-controls'))
    assert.match(dialog.textContent, /기타는 눌러서 편집하고, 다른 라벨은 다시 누르면 해제돼요/)
    const work = find('dialog button[aria-pressed]')
    assert.equal(work.getAttribute('aria-pressed'), String(Boolean(id)))
    assert.ok(doc.activeElement === work)
    await click(work)
    closed()
  }
  assert.deepEqual(picks, [['3'], ['3']])
})

test('부모 트랩과 독립된 Tab 순환, IME, Escape, 바깥 클릭 및 취소', async () => {
  await render('-1')
  await click(trigger())
  assert.ok(doc.activeElement === other())
  await key('Tab')
  assert.ok(doc.activeElement === find('dialog button[aria-label="닫기"]'))
  await key('Tab', true)
  assert.ok(doc.activeElement === other())
  await click(other())
  assert.ok(doc.activeElement === find('input[type=text]'))
  await key('Escape', false, true)
  assert.ok(doc.querySelector('dialog[open]'))
  await key('Escape')
  closed()
  assert.deepEqual(parentKeys, [])
  await key('Escape')
  assert.deepEqual(parentKeys, ['Escape'])
  await click(trigger())
  await click(find('dialog[open]'))
  closed()
  await click(trigger())
  await act(async () => { find('dialog[open]').dispatchEvent(new win.Event('cancel', { cancelable: true })) })
  closed()
  assert.deepEqual(picks, [])
})

test('기타 입력·색상 및 저장 전 경고, 날짜 변경 시 초기화', async () => {
  await render()
  await click(trigger())
  await click(other())
  assert.ok(find('section button:disabled'))
  const edit = () => act(async () => {
    const input = find('input[type=text]')
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, ' 시험 ')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await edit()
  const warned = () => !win.dispatchEvent(new win.Event('beforeunload', { cancelable: true }))
  assert.ok(warned())
  await render(null, '2026-12-17')
  assert.ok(!warned())
  assert.equal(doc.querySelector('dialog[open]'), null)
  await click(trigger())
  await click(other())
  await edit()
  await click(find('input[value=purple]'))
  await click(find('section button:last-child'))
  closed()
  assert.ok(!warned())
  assert.deepEqual(picks, [['-1', { customName: '시험', customColor: 'purple' }]])
})

test('기타 편집 취소는 기타 버튼으로 복귀하고 해제는 저장된 원래 ID 사용', async () => {
  for (const id of ['42', '-1']) {
    await render(id)
    shortcuts([])
    assert.equal(trigger().getAttribute('aria-label'), '날짜 라벨: 시험')
    assert.ok(trigger().querySelector('.bg-lavender-label'))
    await click(trigger())
    await click(other())
    assert.equal(doc.querySelector('input')?.value, '시험')
    const buttons = [...doc.querySelectorAll<HTMLElement>('section button')]
    await click(buttons[1])
    assert.ok(doc.activeElement === other())
    assert.equal(doc.querySelector('input'), null)
    await click(other())
    await click(find('section button'))
    closed()
  }
  assert.deepEqual(picks, [['42'], ['-1']])
})

test('한국어·영어·일본어 라벨, 빈 상태와 닫기 접근성 이름', async () => {
  for (const [language, title, empty, close, chip, blue] of [
    ['ko', '날짜 라벨', '라벨 없음', '닫기', '더보기', '파랑'],
    ['en', 'Date label', 'No label', 'Close', 'More', 'Blue'],
    ['ja', '日付ラベル', 'ラベルなし', '閉じる', 'もっと見る', '青'],
  ]) {
    await updatePreference('language', language)
    await render()
    assert.equal(trigger().getAttribute('aria-label'), `${title}: ${chip}, ${empty}`)
    assert.equal(trigger().textContent, `⋯${chip}`)
    await click(trigger())
    assert.equal(find('dialog h3').textContent, title)
    await click(other())
    assert.equal(find('input[value=blue]').getAttribute('aria-label'), blue)
    await click(find(`dialog button[aria-label="${close}"]`))
    closed()
  }
})
