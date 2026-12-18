import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc })
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { confirmDialog, alertDialog } = await vite.ssrLoadModule('/src/ui/confirmDialog.ts')
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

const dialog = () => doc.querySelector<HTMLElement>('[role="alertdialog"]')
const button = (action: 'cancel' | 'confirm') =>
  dialog()!.querySelector<HTMLButtonElement>(`button[data-action="${action}"]`)!
const key = (target: HTMLButtonElement | Window, value: string, shiftKey = false) =>
  target.dispatchEvent(new win.KeyboardEvent('keydown', { key: value, shiftKey, bubbles: true, cancelable: true }))

test('확인 창: 경고 역할과 이름을 제공하고, 위험한 선택은 취소에 초점을 두며 Tab과 Escape를 가둔다', async () => {
  const opener = doc.createElement('button')
  doc.body.append(opener)
  opener.focus()
  const pending = confirmDialog({
    message: '정말 지울까요?\n두 번째 줄',
    confirmLabel: '삭제',
    danger: true,
  })
  const node = dialog()!
  assert.ok(node)
  assert.equal(node.getAttribute('aria-modal'), 'true')
  const labelId = node.getAttribute('aria-labelledby')
  assert.ok(labelId)
  assert.equal(doc.getElementById(labelId)?.textContent, '정말 지울까요?\n두 번째 줄')
  assert.equal(node.textContent?.includes('두 번째 줄'), true)
  assert.equal(doc.activeElement, button('cancel'))
  assert.equal(button('cancel').textContent, '취소')
  assert.equal(button('confirm').textContent, '삭제')

  key(doc.activeElement as HTMLButtonElement, 'Tab')
  assert.equal(doc.activeElement, button('confirm'))
  key(doc.activeElement as HTMLButtonElement, 'Tab')
  assert.equal(doc.activeElement, button('cancel'))
  key(doc.activeElement as HTMLButtonElement, 'Tab', true)
  assert.equal(doc.activeElement, button('confirm'))
  assert.equal(doc.querySelectorAll('[role="alertdialog"]').length, 1)

  win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' }))
  assert.equal(await pending, false)
  assert.equal(dialog(), null)
  assert.equal(doc.activeElement, opener)
  opener.remove()
})

test('확인 창: 일반 확인은 확인 버튼에 초점을 두고 클릭·바깥 누르기·새 창으로 결과를 정한다', async () => {
  const pending = confirmDialog({ message: '계속할까요?', confirmLabel: '계속' })
  assert.equal(doc.activeElement, button('confirm'))
  button('confirm').click()
  assert.equal(await pending, true)
  assert.equal(dialog(), null)

  const outside = confirmDialog('바깥을 누르면 취소해요.')
  doc.querySelector<HTMLElement>('.planner-confirm-backdrop')!.click()
  assert.equal(await outside, false)
  assert.equal(dialog(), null)

  const first = confirmDialog('첫 번째')
  const second = confirmDialog('두 번째')
  assert.equal(await first, false)
  assert.equal(dialog()!.textContent?.includes('두 번째'), true)
  button('confirm').click()
  assert.equal(await second, true)
})

test('알림 창: 확인 버튼 하나만 두고 Escape나 바깥 누르기로도 닫는다', async () => {
  const pending = alertDialog('로그아웃하지 못했어요.')
  const node = dialog()!
  assert.ok(node)
  const buttons = [...node.querySelectorAll<HTMLButtonElement>('button')]
  assert.equal(buttons.length, 1)
  assert.equal(buttons[0].textContent, '확인')
  assert.equal(doc.activeElement, buttons[0])
  key(buttons[0], 'Escape')
  await pending
  assert.equal(dialog(), null)

  const another = alertDialog('다시 시도해 주세요.')
  doc.querySelector<HTMLElement>('.planner-confirm-backdrop')!.click()
  await another
  assert.equal(dialog(), null)
})
