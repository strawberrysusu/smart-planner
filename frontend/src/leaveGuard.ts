let guard: (() => boolean) | null = null

export function setLeaveGuard(check: (() => boolean) | null) {
  guard = check
}

export function canLeavePage() {
  return guard === null || guard()
}
