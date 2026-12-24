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
async function mount(t: TestContext, props = {}, onSave?: (data: { spoons: number }) => unknown) {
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
    onSave: onSave ?? (({ subtasks, dueDate, dueTime }: { subtasks: TaskSubtask[], dueDate?: string, dueTime?: string }) => {
      deadlines.push({ dueDate, dueTime })
      saves.push(subtasks)
    }),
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
  return { host, deadlines, saves, close, box, input, enter, check, save, clickAdd: () => act(async () => { add.click() }) }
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

const press = (host: { querySelector: typeof doc.querySelector }) =>
  act(async () => { host.querySelector<HTMLButtonElement>('button[type=submit]')!.click() })
const fill = (box: HTMLInputElement, value: string) => act(async () => {
  setValue.call(box, value)
  box.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
})

test('달력에서 연 새 할 일도 마감일 없이 시작하고, 마감일을 켜면 고른 날짜가 들어간다', async t => {
  const first = await mount(t, { anchorDate: '2026-12-14' })
  await first.save()
  assert.deepEqual(first.deadlines, [{ dueDate: undefined, dueTime: undefined }])
  const second = await mount(t, { anchorDate: '2026-12-14' })
  const turnOn = [...second.host.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent?.includes('마감일 없음'))!
  await act(async () => { turnOn.click() })
  await second.save()
  assert.deepEqual(second.deadlines, [{ dueDate: '2026-12-14', dueTime: undefined }])
})

test('추가를 누르지 않은 세부 단계도 저장할 때 함께 들어간다', async t => {
  const { host, saves, input } = await mount(t)
  await input('  자기소개  ')
  await press(host)
  assert.deepEqual(saves.map(steps => steps.map(s => s.title)), [['자기소개']])
})

test('저장에 실패하면 적은 내용을 둔 채 창이 남고, 다시 누르면 같은 내용을 보낸다', async t => {
  const sent: string[] = []
  const answers = [false, true]
  const { host, close, input } = await mount(t, {}, async data => { sent.push(JSON.stringify(data)); return answers.shift()! })
  await fill(host.querySelector<HTMLInputElement>('#task-title')!, '적던 제목')
  await input('자기소개')
  await press(host)
  assert.equal(close.mock.callCount(), 0)
  assert.equal(host.querySelector<HTMLInputElement>('#task-title')!.value, '적던 제목')
  assert.match(host.querySelector('[role=alert]')!.textContent, /저장하지 못했어요/)
  await press(host)
  assert.equal(close.mock.callCount(), 1)
  assert.equal(sent.length, 2)
  assert.equal(sent[0], sent[1])
})

test('예상 부하는 지우고 음수로 다시 적을 수 있고, 적은 숫자로 저장한다', async t => {
  const spoons: number[] = []
  const { host } = await mount(t, {}, data => { spoons.push(data.spoons) })
  const box = host.querySelector<HTMLInputElement>('#task-spoons')!
  await fill(box, '')
  assert.equal(box.value, '')
  await fill(box, '-3')
  assert.equal(box.value, '-3')
  await press(host)
  assert.deepEqual(spoons, [-3])
})

test('접힌 예상 부하 값이 잘못되면 칸을 펼치고 까닭을 보여 준다', async t => {
  const { host, saves } = await mount(t)
  const box = host.querySelector<HTMLInputElement>('#task-spoons')!
  const details = host.querySelector('details')!
  for (const wrong of ['1.3', '11', '']) {
    await fill(box, wrong)
    details.removeAttribute('open')
    await press(host)
    assert.equal(saves.length, 0)
    assert.ok(details.hasAttribute('open'))
    assert.match(host.querySelector('[role=alert]')!.textContent, /0\.5 단위/)
  }
  await fill(box, '2.5')
  assert.equal(host.querySelector('[role=alert]'), null)
  await press(host)
  assert.equal(saves.length, 1)
})

test('저장이 끝나 창이 닫히는 사이에 또 눌러도 한 번만 저장한다', async t => {
  let saves = 0
  const { host, close } = await mount(t, {}, async () => { saves++; return true })
  await press(host)
  await press(host)
  assert.equal(saves, 1)
  assert.equal(close.mock.callCount(), 1)
})

for (const [name, initialTask] of [['새 할 일', null], ['할 일 수정', dated]] as const) {
  test(`${name}: 응답을 기다리는 동안 입력을 잠그고, 거절되면 까닭을 보여 주며 적은 글을 남긴다`, async t => {
    let answer!: (result: boolean | string) => void
    const { host, close } = await mount(t, { initialTask }, () => new Promise(done => { answer = done }))
    const title = host.querySelector<HTMLInputElement>('#task-title')!
    await fill(title, '고친 제목')
    title.focus()
    await press(host)
    // happy-dom은 fieldset의 잠금을 안쪽 칸의 disabled로 알려 주지 않으므로 어느 fieldset에 든 칸인지 본다.
    const fields = [...host.querySelectorAll('form :is(input, select, textarea, button)')]
    assert.ok(fields.length > 5)
    for (const field of fields) assert.ok(field.closest('fieldset[disabled]'), field.outerHTML.slice(0, 80))
    await act(async () => { title.blur(); answer('다른 기기에서 먼저 바꿨어요.') })
    assert.equal(close.mock.callCount(), 0)
    assert.equal(host.querySelector('form fieldset[disabled]'), null)
    assert.equal(host.querySelector('[role=alert]')!.textContent, '다른 기기에서 먼저 바꿨어요.')
    assert.equal(title.value, '고친 제목')
    assert.equal(doc.activeElement, title, '초점이 창 안으로 돌아와 Esc가 듣는다')
    await press(host)
    await act(async () => answer(true))
    assert.equal(close.mock.callCount(), 1)
  })
}

test('새 할 일은 에너지 유형에서 회복을 고를 수 없고, 예전에 회복으로 만든 할 일을 열 때만 회복이 남는다', async t => {
  const kinds = (host: { querySelectorAll: (s: string) => ArrayLike<{ textContent: string | null }> }) => Array.from(host.querySelectorAll('.energy-kinds button'), b => b.textContent)
  const fresh = await mount(t)
  assert.deepEqual(kinds(fresh.host), ['개인 집중', '협업'])
  const old = await mount(t, { initialTask: { ...dated, id: 'rest', layer: 'recovery', spoons: -1.5 } })
  assert.deepEqual(kinds(old.host), ['개인 집중', '협업', '회복'])
})

test('월간 달력에서 연 새 할 일은 누른 날짜를 마감일로 켠 채 시작한다', async t => {
  const { save, deadlines } = await mount(t, { anchorDate: '2026-12-20', defaultDate: '2026-12-20', dueByDefault: true })
  await save()
  assert.deepEqual(deadlines, [{ dueDate: '2026-12-20', dueTime: undefined }])
})

test('휴대폰에서는 새 할 일·할 일 수정 창이 키보드를 먼저 띄우지 않고, 완료 키는 저장하지 않고 입력만 끝낸다', async t => {
  for (const initialTask of [null, { ...dated, id: 'phone' }]) {
    const host = doc.createElement('div')
    doc.body.appendChild(host)
    const root = createRoot(host)
    t.after(async () => {
      await act(async () => root.unmount())
      host.remove()
    })
    const save = t.mock.fn()
    await act(async () => root.render(createElement(TaskModal, {
      isOpen: true, isMobile: true, initialTask, defaultTitle: '면접 준비', defaultDate: '2026-12-14',
      taskLists: [{ id: 'focus', title: '집중' }], defaultListId: 'focus', onClose() {}, onSave: save,
      tasks: [], events: [], dailyCapacity: 10, todayIso: '2026-12-14',
    })))
    const title = host.querySelector<HTMLInputElement>('#task-title')!
    assert.ok(doc.activeElement === title.closest('[role=dialog]'))
    assert.equal(title.getAttribute('enterkeyhint'), 'done')
    for (const isComposing of [true, false]) {
      title.focus()
      const done = new win.KeyboardEvent('keydown', { key: 'Enter', keyCode: 13, isComposing, bubbles: true, cancelable: true })
      await act(async () => { title.dispatchEvent(done) })
      assert.ok(done.defaultPrevented)
      assert.ok(doc.activeElement !== title)
    }
    title.focus()
    await act(async () => host.querySelector<HTMLButtonElement>('button[aria-label="중요 표시"], button[aria-label="중요 표시 해제"]')!.click())
    assert.ok(doc.activeElement !== title, '다른 설정을 누르면 키보드가 내려간다')
    assert.equal(save.mock.callCount(), 0)
  }
})
