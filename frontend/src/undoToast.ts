import './review/trash.css'
import { getCurrentUserId } from './api'
import { tr } from './i18n'

export type UndoOutcome = { ok: boolean; message: string; status?: number }
export type UndoToastOptions = {
  message: string
  onUndo: () => UndoOutcome | Promise<UndoOutcome>
  onChanged?: () => void
  doneMessage?: string
  ariaLabel?: string
  undoLabel?: string
  dismissLabel?: string
  slotId?: string // 알림을 넣을 자리. 없으면 화면 아래에 띄운다.
}

let dismissPrevious: (() => void) | undefined

export function offerUndoToast(options: UndoToastOptions) {
  dismissPrevious?.()
  const owner = getCurrentUserId()
  const bar = document.createElement('aside')
  bar.className = 'planner-trash-undo'
  bar.setAttribute('aria-label', options.ariaLabel ?? tr('실행취소'))
  const message = document.createElement('span')
  message.setAttribute('role', 'status')
  const undo = document.createElement('button')
  undo.type = 'button'
  undo.textContent = options.undoLabel ?? tr('실행취소')
  const close = document.createElement('button')
  close.type = 'button'
  close.setAttribute('aria-label', options.dismissLabel ?? tr('닫기'))
  close.textContent = '✕'
  bar.append(message, undo, close)
  const slot = (options.slotId && document.getElementById(options.slotId)) || document.body
  slot.append(bar)
  message.textContent = options.message
  message.title = options.message
  let timer: number | undefined

  function dismiss() {
    window.clearTimeout(timer)
    bar.remove()
    if (dismissPrevious === dismiss) dismissPrevious = undefined
  }
  function resetTimer() {
    window.clearTimeout(timer)
    timer = window.setTimeout(dismiss, 12000)
  }
  dismissPrevious = dismiss
  close.onclick = dismiss

  undo.onclick = async () => {
    if (owner === null || owner !== getCurrentUserId()) {
      dismiss()
      return
    }
    window.clearTimeout(timer)
    undo.disabled = true
    let result: UndoOutcome
    try {
      result = await options.onUndo()
    } catch {
      result = { ok: false, message: tr('요청을 처리하지 못했습니다.') }
    }
    if (owner !== getCurrentUserId()) {
      dismiss()
      return
    }
    if (result.ok) {
      message.textContent = options.doneMessage ?? result.message
      undo.hidden = true
      options.onChanged?.()
    } else {
      message.textContent = result.message
      undo.disabled = result.status === 404 || result.status === 409
    }
    resetTimer()
  }
  bar.addEventListener('focusin', () => window.clearTimeout(timer))
  bar.addEventListener('focusout', resetTimer)
  bar.onpointerenter = () => window.clearTimeout(timer)
  bar.onpointerleave = resetTimer
  resetTimer()
}
