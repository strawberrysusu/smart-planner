import { tr } from '../i18n.ts'

export type ConfirmOptions = {
  message: string
  title?: string
  confirmLabel?: string
  cancelLabel?: string
  danger?: boolean
  signal?: AbortSignal
}

type DialogEvent = {
  key?: string
  shiftKey?: boolean
  isComposing?: boolean
  target: unknown
  preventDefault(): void
  stopImmediatePropagation(): void
}
type ElementLike = {
  className: string
  dataset: Record<string, string>
  id: string
  textContent: string | null
  type: string
  disabled: boolean
  hidden: boolean
  onclick: (() => void) | null
  isConnected: boolean
  setAttribute(name: string, value: string): void
  append(...nodes: ElementLike[]): void
  addEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
  removeEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
  remove(): void
  focus(options?: { preventScroll?: boolean }): void
}
type DocumentLike = {
  activeElement: ElementLike | null
  body: ElementLike
  createElement(tag: string): ElementLike
  addEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
  removeEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
}
type WindowLike = {
  addEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
  removeEventListener(type: string, listener: (event: DialogEvent) => void, capture?: boolean): void
}

type ActiveDialog = { close: (result: boolean) => void }
let active: ActiveDialog | null = null
let sequence = 0

function openDialog(options: ConfirmOptions, allowCancel: boolean): Promise<boolean> {
  if (options.signal?.aborted) return Promise.resolve(false)
  active?.close(false)
  const foundDoc = (globalThis as unknown as { document?: DocumentLike }).document
  const foundWin = (globalThis as unknown as { window?: WindowLike }).window
  if (!foundDoc || !foundWin) return Promise.resolve(false)
  const doc: DocumentLike = foundDoc
  const win: WindowLike = foundWin
  return new Promise<boolean>((resolve) => {
    const id = `planner-confirm-${++sequence}`
    const titleId = `${id}-title`
    const messageId = `${id}-message`
    const previousFocus = doc.activeElement
    const overlay = doc.createElement('div')
    overlay.className = 'planner-confirm-backdrop'
    const dialog = doc.createElement('div')
    dialog.className = 'planner-confirm-dialog'
    dialog.setAttribute('role', 'alertdialog')
    dialog.setAttribute('aria-modal', 'true')
    if (options.title) {
      dialog.setAttribute('aria-labelledby', titleId)
      dialog.setAttribute('aria-describedby', messageId)
      const heading = doc.createElement('h2')
      heading.id = titleId
      heading.className = 'planner-confirm-title'
      heading.textContent = options.title
      dialog.append(heading)
    } else {
      dialog.setAttribute('aria-labelledby', messageId)
    }
    const message = doc.createElement('p')
    message.id = messageId
    message.className = 'planner-confirm-message'
    message.textContent = options.message
    dialog.append(message)

    const actions = doc.createElement('div')
    actions.className = 'planner-confirm-actions'
    let cancel: ElementLike | null = null
    if (allowCancel) {
      cancel = doc.createElement('button')
      cancel.type = 'button'
      cancel.className = 'planner-confirm-button planner-confirm-cancel'
      cancel.dataset.action = 'cancel'
      cancel.textContent = options.cancelLabel ?? tr('취소')
      actions.append(cancel)
    }
    const confirm = doc.createElement('button')
    confirm.type = 'button'
    confirm.className = `planner-confirm-button planner-confirm-ok${options.danger ? ' danger' : ''}`
    confirm.dataset.action = 'confirm'
    confirm.textContent = options.confirmLabel ?? tr('확인')
    actions.append(confirm)
    dialog.append(actions)
    overlay.append(dialog)
    doc.body.append(overlay)

    let settled = false
    const cancelDialog = () => close(false)
    function close(result: boolean) {
      if (settled) return
      settled = true
      options.signal?.removeEventListener('abort', cancelDialog)
      win.removeEventListener('keydown', onKeyDown, true)
      doc.removeEventListener('keydown', onKeyDown, true)
      overlay.remove()
      if (active === controller) active = null
      if (previousFocus?.isConnected) {
        try {
          previousFocus.focus({ preventScroll: true })
        } catch {
          previousFocus.focus()
        }
      }
      resolve(result)
    }
    const controller: ActiveDialog = { close }
    active = controller
    options.signal?.addEventListener('abort', cancelDialog)

    function onKeyDown(event: DialogEvent) {
      if (settled || event.isComposing) return
      event.stopImmediatePropagation()
      if (event.key === 'Escape') {
        event.preventDefault()
        close(false)
        return
      }
      if (event.key !== 'Tab') return
      const buttons = [cancel, confirm].filter((button): button is ElementLike => button !== null && !button.disabled && !button.hidden)
      if (buttons.length === 0) return
      event.preventDefault()
      const activeElement = doc.activeElement
      const index = activeElement === null ? -1 : buttons.indexOf(activeElement)
      const next = event.shiftKey
        ? (index <= 0 ? buttons.length - 1 : index - 1)
        : (index === -1 || index === buttons.length - 1 ? 0 : index + 1)
      buttons[next]?.focus()
    }

    win.addEventListener('keydown', onKeyDown, true)
    doc.addEventListener('keydown', onKeyDown, true)
    overlay.addEventListener('click', (event) => {
      if (event.target === overlay) close(false)
    })
    if (cancel) cancel.onclick = () => close(false)
    confirm.onclick = () => close(true)
    const initial = allowCancel && options.danger ? cancel : confirm
    initial?.focus({ preventScroll: true })
  })
}

export function confirmDialog(options: ConfirmOptions | string): Promise<boolean> {
  return openDialog(typeof options === 'string' ? { message: options } : options, true)
}

export function alertDialog(message: string, options: { title?: string; confirmLabel?: string } = {}): Promise<void> {
  return openDialog({ ...options, message }, false).then(() => undefined)
}
