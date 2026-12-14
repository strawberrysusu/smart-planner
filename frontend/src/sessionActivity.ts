// 이 파일 한눈에 보기: sessionActivity.ts
//
// 로그인 상태를 확인할 때 탭이 실제로 보였는지, 사람이 사용 중인지 판단할 단서를 모아요.
// 예를 들어 면접 답을 쓰는 중에는 아직 저장 버튼을 누르지 않았어도 키보드 입력이 계속 생겨요.
// App.tsx가 감시를 시작하고 여기서는 신호만 보내요. 서버에 언제 요청할지는 api.ts의 noteUserActivity가 정해요.
// PageEvents의 &는 이벤트를 받을 기능과 표시 상태 두 조건을 다 갖춘 값을 받는다는 뜻이에요.

// 타이머로 활동을 만들어 내지 않는다. 보이는 탭의 실제 조작에만 반응한다.
type PageEvents = EventTarget & { readonly visibilityState: 'visible' | 'hidden' }

export function watchUserActivity(page: PageEvents, notify: () => void) {
  // scroll은 scrollTop을 코드로 바꿔도 브라우저가 발생시킨다. 스크롤 자체가 아니라
  // 터치·마우스 누름, 휠·트랙패드, 키 입력을 센다. 보조기기는 click만 보낼 수도 있다.
  const events = ['pointerdown', 'wheel', 'keydown', 'input', 'click'] as const
  const options = { capture: true, passive: true }
  // 두 조건을 &&로 연결했으므로 둘 다 맞아야 해요. isTrusted는 브라우저가 생성한 이벤트인지 알려 줘요.
  // 알림을 자동으로 읽어 오거나 코드가 이벤트를 직접 만들어 보낸 경우를 실제 키 입력처럼 처리하지 않아요.
  function onActivity(event: Event) {
    if (page.visibilityState === 'visible' && event.isTrusted) notify()
  }
  // 목록에 있는 이벤트 이름마다 같은 함수를 연결해요. 아래 return은 그 연결을 모두 끊는 함수를 돌려줘요.
  // 로그아웃하거나 화면이 닫힐 때 App이 이 함수를 실행해야 다시 로그인했을 때 같은 신호가 겹치지 않아요.
  for (const name of events) page.addEventListener(name, onActivity, options)
  return () => {
    for (const name of events) page.removeEventListener(name, onActivity, options)
  }
}

// 백그라운드로 미리 열린 탭은 실제로 보이는 순간에 한 번만 세션을 복원한다.
export function whenFirstVisible(page: PageEvents, start: () => void) {
  // 이미 보이는 탭이면 맨 아래 check()가 바로 시작해요. 숨은 탭이라면 이벤트를 기다려요.
  // 처음 보였을 때 감시를 해제해 단 한 번만 시작해요. 이후 탭 복귀는 App의 onVisible이 따로 처리해요.
  function check() {
    if (page.visibilityState !== 'visible') return
    page.removeEventListener('visibilitychange', check)
    start()
  }
  page.addEventListener('visibilitychange', check)
  check()
  return () => page.removeEventListener('visibilitychange', check)
}
