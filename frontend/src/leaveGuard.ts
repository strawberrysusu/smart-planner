// 이 파일 한눈에 보기: leaveGuard.ts
// ==========================================================================
// [작성 중에 화면을 닫으면?]
// 현재 열려 있는 일정·할 일 입력 창이나 면접 연습 화면에서 이동해도 되는지 판단하는 함수 한 개를 맡겨요.
// PlannerApp은 브라우저 기록을 이동할 때 canLeavePage를 호출해요. 탭 닫기와 새로고침은
// 각 화면이 따로 등록한 beforeunload로 확인해요.
// ==========================================================================

export type LeaveCheck = () => boolean | Promise<boolean>

let guard: LeaveCheck | null = null

export function setLeaveGuard(check: LeaveCheck | null) {
  guard = check
}

export function canLeavePage(): boolean | Promise<boolean> {
  // ||는 앞이 참이면 뒤를 실행하지 않아요. guard가 없으면 바로 true예요.
  // 함수가 있다면 guard()로 지금 실행하고 사용자가 취소를 골랐다면 false를 돌려줘요.
  return guard === null || guard()
}
