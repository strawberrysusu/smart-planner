// 저장하지 않은 글이 있는 화면을 떠나기 전에 물어보는 장치.
// 지금은 면접 연습 화면이 쓴다: 화면이 뜰 때 "떠나도 되는지 묻는 함수"를 등록하고, 사라질 때 지운다.
// App 은 아래(휴대폰)·왼쪽(PC) 메뉴로 다른 칸에 가기 전에 canLeavePage() 를 불러서, false 면 가지 않는다
let guard: (() => boolean) | null = null

// 떠나기 전에 물어볼 함수를 등록한다. null 을 넘기면 지운다
export function setLeaveGuard(check: (() => boolean) | null) {
  guard = check
}

// 지금 화면을 떠나도 되면 true (등록된 함수가 없으면 언제나 true)
export function canLeavePage() {
  return guard === null || guard()
}
