// 타이머로 활동을 만들어 내지 않는다. 보이는 탭의 실제 조작에만 반응한다.
type PageEvents = EventTarget & { readonly visibilityState: 'visible' | 'hidden' }

export function watchUserActivity(page: PageEvents, notify: () => void) {
  const events = ['pointerdown', 'keydown', 'input', 'scroll'] as const
  const options = { capture: true, passive: true } // 내부 스크롤 영역의 버블링하지 않는 scroll 도 받는다
  function onActivity(event: Event) {
    if (page.visibilityState === 'visible' && event.isTrusted) notify()
  }
  for (const name of events) page.addEventListener(name, onActivity, options)
  return () => {
    for (const name of events) page.removeEventListener(name, onActivity, options)
  }
}

// 백그라운드로 미리 열린 탭은 실제로 보이는 순간에 한 번만 세션을 복원한다.
export function whenFirstVisible(page: PageEvents, start: () => void) {
  function check() {
    if (page.visibilityState !== 'visible') return
    page.removeEventListener('visibilitychange', check)
    start()
  }
  page.addEventListener('visibilitychange', check)
  check()
  return () => page.removeEventListener('visibilitychange', check)
}
