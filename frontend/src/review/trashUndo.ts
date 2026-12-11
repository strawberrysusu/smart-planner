import { api, getCurrentUserId } from '../api'
import './trash.css'

export function restoreSchedule(id: number, revision: number) {
  return api<null>('POST', `/api/calendar/trash/${id}/restore?revision=${revision}`)
}

// The latest shortcut stays available without opening the tools dialog. Older deletes remain in Trash.
let dismissPrevious: (() => void) | undefined
export function offerTrashUndo(id: number, revision: number, onChanged: () => void) {
  dismissPrevious?.()
  const owner = getCurrentUserId()
  const bar = document.createElement('aside')
  bar.className = 'planner-trash-undo'
  bar.setAttribute('aria-label', '일정 삭제 실행취소')
  const message = document.createElement('span')
  message.setAttribute('role', 'status')
  const undo = document.createElement('button')
  undo.type = 'button'; undo.textContent = '실행취소'
  const close = document.createElement('button')
  close.type = 'button'; close.textContent = '닫기'
  bar.append(message, undo, close)
  document.body.append(bar)
  message.textContent = '일정을 휴지통으로 옮겼어요.'
  let timer: number | undefined
  function dismiss() {
    window.clearTimeout(timer); bar.remove()
    if (dismissPrevious === dismiss) dismissPrevious = undefined
  }
  function resetTimer() { window.clearTimeout(timer); timer = window.setTimeout(dismiss, 12000) }
  dismissPrevious = dismiss
  close.onclick = dismiss
  undo.onclick = async () => {
    if (owner === null || owner !== getCurrentUserId()) { dismiss(); return }
    window.clearTimeout(timer); undo.disabled = true
    const result = await restoreSchedule(id, revision)
    if (owner !== getCurrentUserId()) { dismiss(); return }
    if (result.ok) { message.textContent = '원래 일정으로 복원했어요.'; undo.hidden = true; onChanged() }
    else { message.textContent = result.message; undo.disabled = result.status === 404 || result.status === 409 }
    resetTimer()
  }
  bar.addEventListener('focusin', () => window.clearTimeout(timer)); bar.addEventListener('focusout', resetTimer)
  bar.onpointerenter = () => window.clearTimeout(timer); bar.onpointerleave = resetTimer
  resetTimer()
}
