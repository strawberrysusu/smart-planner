export type LeaveCheck = () => boolean | Promise<boolean>

let guard: LeaveCheck | null = null

export function setLeaveGuard(check: LeaveCheck | null) {
  guard = check
}

export function canLeavePage(): boolean | Promise<boolean> {
  return guard === null || guard()
}
