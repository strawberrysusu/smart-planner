type PageEvents = EventTarget & { readonly visibilityState: 'visible' | 'hidden' }

export function watchUserActivity(page: PageEvents, notify: () => void) {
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
