// 이 파일 한눈에 보기: trashUndo.ts
// [무엇이 보이나요]
// 일정을 지우면 화면 아래에 "일정을 휴지통으로 옮겼어요."와 실행취소·닫기가 잠시 나타나요.
// 예를 들어 A 를 지우고 이어서 B 를 지우면 이 안내에서 되살리는 것은 B 예요. A 는 휴지통에서 찾을 수 있어요.
//
// [코드 흐름]
// 삭제가 성공한 화면 → offerTrashUndo → 실행취소 클릭 → restoreSchedule → 서버의 TrashController.
// 여기서는 브라우저가 관리하는 화면 요소(DOM)를 직접 만들고 붙여요. 복원에 성공하면 바깥 화면이 새로 읽어요.

// api 로 서버에 부탁하고 getCurrentUserId 로 지금 로그인한 사람을 확인해요. CSS 는 안내 상자의 모양이에요.
import { api, getCurrentUserId } from '../api'
import './trash.css'
import { tr } from '../i18n.ts'

// 이 함수는 휴지통 화면에서도 불러요. id 가 42, revision 이 1이면 /42/restore?revision=1 로 요청해요.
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

// 직전 안내를 닫을 함수를 파일 안에 기억해요. undefined 는 아직 닫을 안내가 없다는 뜻이에요.
// The latest shortcut stays available without opening the tools dialog. Older deletes remain in Trash.
let dismissPrevious: (() => void) | undefined
// offerTrashUndo 는 방금 지운 일정 번호, 삭제 뒤 변경 번호, 복원 후 부를 동작을 받아요.
export function offerTrashUndo(id: number, revision: number, onChanged: () => void, deleted?: { date: string; title: string }) {
  // ?.() 는 이전 닫기 함수가 있을 때만 실행해요. 안내를 만들 때의 회원도 기억해 둬요.
  dismissPrevious?.()
  const owner = getCurrentUserId()
  // createElement 는 새 화면 요소를 만들어요. aside 는 안내 전체, span 은 안에서 바뀔 문장이에요.
  const bar = document.createElement('aside')
  bar.className = 'planner-trash-undo'
  bar.setAttribute('aria-label', tr('일정 삭제 실행취소'))
  // role="status" 로 안내가 바뀔 때 화면 읽기 도구에도 알릴 수 있게 해요.
  const message = document.createElement('span')
  message.setAttribute('role', 'status')
  // 단추 두 개를 준비해요. type 을 button 으로 두면 양식 전송용으로 작동하지 않아요.
  const undo = document.createElement('button')
  undo.type = 'button'; undo.textContent = tr('실행취소')
  const close = document.createElement('button')
  close.type = 'button'; close.textContent = tr('닫기')
  // append 는 만들었던 요소들을 실제 화면에 붙여요. textContent 는 글자를 그대로 표시해요.
  bar.append(message, undo, close)
  const slot = document.getElementById('planner-undo-slot') ?? document.body
  slot.append(bar)
  message.textContent = deleted ? tr('{0} · {1} 삭제', deleted.date, deleted.title) : tr('일정을 휴지통으로 옮겼어요.')
  let timer: number | undefined

  // dismiss 는 예약한 자동 닫기를 취소한 뒤 안내를 떼요. 새 안내가 생겼다면 그 안내의 닫기 함수는 건드리지 않아요.
  function dismiss() {
    window.clearTimeout(timer); bar.remove()
    if (dismissPrevious === dismiss) dismissPrevious = undefined
  }
  // 12,000밀리초는 12초예요. 시간을 다시 잴 때는 먼저 이전 예약을 취소해요.
  function resetTimer() { window.clearTimeout(timer); timer = window.setTimeout(dismiss, 12000) }
  dismissPrevious = dismiss
  close.onclick = dismiss

  // 실행취소를 누르면 async 함수가 시작돼요. 회원이 바뀌었다면 안내를 닫고 끝내요.
  undo.onclick = async () => {
    if (owner === null || owner !== getCurrentUserId()) { dismiss(); return }
    // 서버 답을 받는 동안 자동으로 닫히거나 또 클릭되지 않게 해요. await 다음에는 계정을 다시 확인해요.
    window.clearTimeout(timer); undo.disabled = true
    const result = await restoreSchedule(id, revision)
    if (owner !== getCurrentUserId()) { dismiss(); return }
    // 성공하면 버튼을 감추고 달력에 알려요. 404(찾을 수 없음)나 409(현재 상태와 충돌)는 같은 정보로 재시도하지 않도록 막아요.
    if (result.ok) { message.textContent = tr('원래 일정으로 복원했어요.'); undo.hidden = true; onChanged() }
    else { message.textContent = result.message; undo.disabled = result.status === 404 || result.status === 409 }
    resetTimer()
  }
  // 키보드로 안에 들어가거나 마우스를 올린 동안은 읽을 시간을 줘요. 벗어나면 12초를 새로 세어요.
  bar.addEventListener('focusin', () => window.clearTimeout(timer)); bar.addEventListener('focusout', resetTimer)
  bar.onpointerenter = () => window.clearTimeout(timer); bar.onpointerleave = resetTimer
  resetTimer()
}
