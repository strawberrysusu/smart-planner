import { api, getCurrentUserId } from '../api'
import './trash.css'
import { tr } from '../i18n.ts'

export async function restoreSchedule(id: number, revision: number) {
  const owner = getCurrentUserId()
  const path = `/api/calendar/trash/${id}/restore?revision=${revision}`
  const result = await api<null>('POST', path)
  if (result.status !== 409 || result.code !== 'DUPLICATE_SCHEDULE' || owner === null || owner !== getCurrentUserId()) return result
  if (!window.confirm(tr('{0}\n\n복원해서 두 일정을 모두 유지할까요? 취소하면 휴지통에 남아요.', result.message)) || owner !== getCurrentUserId()) {
    return { ...result, status: 0, code: 'RESTORE_CANCELLED', message: tr('복원을 취소했어요.') }
  }
  return api<null>('POST', path + '&keepBoth=true')
}

let dismissPrevious: (() => void) | undefined
export function offerTrashUndo(id: number, revision: number, onChanged: () => void, deleted?: { date: string; title: string }) {
  dismissPrevious?.()
  const owner = getCurrentUserId()
  const bar = document.createElement('aside')
  bar.className = 'planner-trash-undo'
  bar.setAttribute('aria-label', tr('일정 삭제 실행취소'))
  const message = document.createElement('span')
  message.setAttribute('role', 'status')
  const undo = document.createElement('button')
  undo.type = 'button'; undo.textContent = tr('실행취소')
  const close = document.createElement('button')
  close.type = 'button'; close.textContent = tr('닫기')
  bar.append(message, undo, close)
  const slot = document.getElementById('planner-undo-slot') ?? document.body
  slot.append(bar)
  message.textContent = deleted ? tr('{0} · {1} 삭제', deleted.date, deleted.title) : tr('일정을 휴지통으로 옮겼어요.')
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
    if (result.ok) { message.textContent = tr('원래 일정으로 복원했어요.'); undo.hidden = true; onChanged() }
    else { message.textContent = result.message; undo.disabled = result.status === 404 || result.status === 409 }
    resetTimer()
  }
  bar.addEventListener('focusin', () => window.clearTimeout(timer)); bar.addEventListener('focusout', resetTimer)
  bar.onpointerenter = () => window.clearTimeout(timer); bar.onpointerleave = resetTimer
  resetTimer()
}
