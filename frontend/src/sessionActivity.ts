// 타이머로 활동을 만들어 내지 않는다. 보이는 탭의 실제 조작에만 반응한다.
type PageEvents = EventTarget & { readonly visibilityState: 'visible' | 'hidden' }

export function watchUserActivity(page: PageEvents, notify: () => void) {
  // scroll은 scrollTop을 코드로 바꿔도 브라우저가 발생시킨다. 스크롤 자체가 아니라
  // 터치·마우스 누름, 휠·트랙패드, 키 입력을 센다. 보조기기는 click만 보낼 수도 있다.
  const events = ['pointerdown', 'wheel', 'keydown', 'input', 'click'] as const
  const options = { capture: true, passive: true }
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
