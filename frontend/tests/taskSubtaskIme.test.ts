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
async function mount(t: TestContext, props = {}) {
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })
  const deadlines: { dueDate?: string, dueTime?: string }[] = []
  const saves: TaskSubtask[][] = []
  const close = t.mock.fn()
  await act(async () => root.render(createElement(TaskModal, {
    isOpen: true, initialTask: null, defaultTitle: '면접 준비', defaultDate: '2026-12-14',
    taskLists: [{ id: 'focus', title: '집중' }], defaultListId: 'focus', onClose: close,
    tasks: [], events: [], dailyCapacity: 10, todayIso: '2026-12-14', ...props,
    onSave: ({ subtasks, dueDate, dueTime }: { subtasks: TaskSubtask[], dueDate?: string, dueTime?: string }) => {
      deadlines.push({ dueDate, dueTime })
      saves.push(subtasks)
    },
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
  return { host, deadlines, box, input, enter, check, save, clickAdd: () => act(async () => { add.click() }) }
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

test('새 할 일은 마감일과 시각 없이 저장한다', async t => {
  const { host, deadlines, save } = await mount(t)
  assert.equal(host.querySelector('#task-due'), null)
  await save()
  assert.deepEqual(deadlines, [{ dueDate: undefined, dueTime: undefined }])
})

const dated = { id: 'edit', title: '준비', dueDate: '2026-12-14', dueTime: '14:00', spoons: 2, subtasks: [] }

test('기존 마감일을 해제하면 시각도 지운다', async t => {
  const { host, deadlines, save } = await mount(t, { initialTask: dated })
  await act(async () => { host.querySelector<HTMLInputElement>('#task-deadline')!.click() })
  await save()
  assert.deepEqual(deadlines, [{ dueDate: undefined, dueTime: undefined }])
})

test('일정과 수정 중인 할 일을 한 번씩 계산하고 여유 있는 날로 시각을 유지해 옮긴다', async t => {
  const { host, deadlines, save } = await mount(t, {
    initialTask: dated, calendarMonth: '2026-12',
    events: [{ date: dated.dueDate, startTime: '09:00', endTime: '12:00', spoons: 6 }],
    tasks: [dated, { id: 'busy', dueDate: '2026-12-15', spoons: 7 },
      { id: 'done', completed: true, dueDate: '2026-12-16', spoons: 9 },
      { id: 'archive', archivedAt: 1, dueDate: '2026-12-16', spoons: 9 }],
  })
  const balance = host.querySelector('[aria-live="polite"]')!
  assert.match(balance.textContent, /8 \/ 10/)
  await act(async () => { balance.querySelector<HTMLButtonElement>('button')!.click() })
  assert.match(balance.textContent, /2 \/ 10/)
  await save()
  assert.deepEqual(deadlines, [{ dueDate: '2026-12-16', dueTime: '14:00' }])
})

test('마감일을 선택하면 회복을 반영하고 여유 있는 날이 없을 때도 저장할 수 있다', async t => {
  const { host, deadlines, save } = await mount(t, {
    tasks: [
      ...Array.from({ length: 8 }, (_, i) => ({ id: String(i), dueDate: '2026-12-' + (14 + i), spoons: 9 })),
      { id: 'rest', dueDate: dated.dueDate, spoons: -2 },
    ],
  })
  await act(async () => { host.querySelector<HTMLInputElement>('#task-deadline')!.click() })
  const balance = host.querySelector('[aria-live="polite"]')!
  assert.match(balance.textContent, /할 일만 반영/)
  assert.match(balance.textContent, /8\.5 \/ 10/)
  assert.equal(balance.querySelector('button'), null)
  await save()
  assert.deepEqual(deadlines, [{ dueDate: dated.dueDate, dueTime: undefined }])
})
