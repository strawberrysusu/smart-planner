// 이 파일 한눈에 보기: trashUndo.ts
// [무엇이 보이나요]
// 일정을 지우면 화면 아래에 "일정을 휴지통으로 옮겼어요."와 실행취소·닫기가 잠시 나타나요.
// 예를 들어 A 를 지우고 이어서 B 를 지우면 이 안내에서 되살리는 것은 B 예요. A 는 휴지통에서 찾을 수 있어요.
//
// [코드 흐름]
// 삭제가 성공한 화면 → offerTrashUndo → 실행취소 클릭 → restoreSchedule → 서버의 TrashController.
// 여기서는 브라우저가 관리하는 화면 요소(DOM)를 직접 만들고 붙여요. 복원에 성공하면 바깥 화면이 새로 읽어요.

import { api, getCurrentUserId } from '../api'
import { confirmDialog } from '../ui/confirmDialog'
import { offerUndoToast } from '../undoToast'
import { tr } from '../i18n.ts'

// 이 함수는 휴지통 화면에서도 불러요. id 가 42, revision 이 1이면 /42/restore?revision=1 로 요청해요.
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
