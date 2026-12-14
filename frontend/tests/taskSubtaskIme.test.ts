import assert from 'node:assert/strict'
import { after, test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { TaskSubtask } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { TaskModal } = await vite.ssrLoadModule('/src/ui/components/TaskModal.tsx')
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

const setValue = Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!
async function mount(t: TestContext) {
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })
  const saves: TaskSubtask[][] = []
  const close = t.mock.fn()
  await act(async () => root.render(createElement(TaskModal, {
    isOpen: true, initialTask: null, defaultTitle: '면접 준비', defaultDate: '2026-12-14',
    taskLists: [{ id: 'focus', title: '집중' }], defaultListId: 'focus', onClose: close,
    onSave: ({ subtasks }: { subtasks: TaskSubtask[] }) => saves.push(subtasks),
  })))
  const box = host.querySelector<HTMLInputElement>('input[placeholder^="세부 단계"]')!
  box.focus()
  const add = [...host.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === '추가')!
  const submit = host.querySelector<HTMLButtonElement>('button[type=submit]')!
  const input = (value: string, isComposing = false) => act(async () => {
    setValue.call(box, value)
    box.dispatchEvent(new win.InputEvent('input', {
      bubbles: true, isComposing, inputType: isComposing ? 'insertCompositionText' : 'insertText',
    }))
  })
  const enter = (type: 'keydown' | 'keyup', isComposing = false, keyCode = 13) => act(async () => {
    const event = new win.KeyboardEvent(type, {
      bubbles: true, cancelable: true, key: 'Enter', code: 'Enter', isComposing, keyCode,
    })
    box.dispatchEvent(event)
    if (type === 'keydown') assert.ok(event.defaultPrevented)
  })
  const check = (...titles: string[]) => {
    const rows = [...host.querySelectorAll('button[aria-label="단계 삭제"]')]
    assert.deepEqual(rows.map(row => row.parentElement!.querySelector('span')!.textContent), titles)
    assert.equal(saves.length, 0)
    assert.equal(close.mock.callCount(), 0)
  }
  const save = async (...titles: string[]) => {
    check(...titles)
    await act(async () => { submit.click() })
    assert.equal(saves.length, 1)
    assert.deepEqual(saves[0].map(({ title, completed }) => ({ title, completed })),
      titles.map(title => ({ title, completed: false })))
    assert.equal(close.mock.callCount(), 1)
  }
  return { box, input, enter, check, save, clickAdd: () => act(async () => { add.click() }) }
}

for (const [flag, isComposing, keyCode] of [['isComposing', true, 13], ['keyCode 229', false, 229]] as const) {
  test(`세부 단계: 한글 조합 중 Enter(${flag})는 확정된 내용만 키를 뗄 때까지 한 번 추가한다`, async t => {
    const { box, input, enter, check, save } = await mount(t)
    await input('기업 조')
    await act(async () => {
      box.dispatchEvent(new win.CompositionEvent('compositionstart', { bubbles: true }))
    })
    await input('기업 조ㅅ', true)
    await enter('keydown', isComposing, keyCode)
    check()
    assert.equal(box.value, '기업 조ㅅ')
    await act(async () => {
      setValue.call(box, '기업 조사')
      const end = new win.CompositionEvent('compositionend', { bubbles: true })
      box.dispatchEvent(Object.assign(end, { data: '사' }))
    })
    await input('기업 조사')
    await enter('keyup')
    assert.equal(box.value, '')
    await save('기업 조사')
  })
}

test('세부 단계: 일반 Enter와 추가 버튼으로 입력한 순서대로 한 번씩 저장한다', async t => {
  const { box, input, enter, check, clickAdd, save } = await mount(t)
  await input('  Java  ')
  await enter('keydown')
  await enter('keyup')
  check('Java')
  assert.equal(box.value, '')
  await input('  자기소개  ')
  await clickAdd()
  assert.equal(box.value, '')
  await save('Java', '자기소개')
})

test('세부 단계: 빈 값과 공백은 Enter나 추가 버튼으로 추가되지 않는다', async t => {
  const { input, enter, check, clickAdd, save } = await mount(t)
  for (const value of ['', '   ']) {
    await input(value)
    await enter('keydown')
    await enter('keyup')
    check()
    await input(value)
    await clickAdd()
    check()
  }
  await save()
})
