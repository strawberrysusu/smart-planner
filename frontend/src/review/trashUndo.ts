import { api, getCurrentUserId } from '../api'
import { confirmDialog } from '../ui/confirmDialog'
import { offerUndoToast } from '../undoToast'
import { tr } from '../i18n.ts'

export async function restoreSchedule(id: number, revision: number) {
  const owner = getCurrentUserId()
  const path = `/api/calendar/trash/${id}/restore?revision=${revision}`
  const result = await api<null>('POST', path)
  if (result.status !== 409 || result.code !== 'DUPLICATE_SCHEDULE' || owner === null || owner !== getCurrentUserId()) return result
  const keepBoth = await confirmDialog({
    message: tr('{0}\n\n복원해서 두 일정을 모두 유지할까요? 취소하면 휴지통에 남아요.', result.message),
    confirmLabel: tr('복원'),
    cancelLabel: tr('취소'),
  })
  if (!keepBoth || owner !== getCurrentUserId()) {
    return { ...result, status: 0, code: 'RESTORE_CANCELLED', message: tr('복원을 취소했어요.') }
  }
  return api<null>('POST', path + '&keepBoth=true')
}

export function offerTrashUndo(id: number, revision: number, onChanged: () => void, deleted?: { date: string; title: string }) {
  offerUndoToast({
    message: deleted ? tr('{0} · {1} 삭제', deleted.date, deleted.title) : tr('일정을 휴지통으로 옮겼어요.'),
    ariaLabel: tr('일정 삭제 실행취소'),
    onUndo: () => restoreSchedule(id, revision),
    doneMessage: tr('원래 일정으로 복원했어요.'),
    onChanged,
  })
}
