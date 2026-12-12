// 이 파일 한눈에 보기: sessionActivity.test.ts
// 면접 답변을 입력하는 사람과 브라우저 창만 열어 둔 사람을 어떻게 구별할까요?
// src/sessionActivity.ts가 '사람이 쓰고 있어요'라고 알린 횟수를 세어 봐요. 이 알림을 받아 서버에
// 언제 보낼지 정하는 코드는 src/api.ts에 있고, 실제 네트워크 요청 간격은 api.test.ts에서 따로 확인해요.

import assert from 'node:assert/strict'
import { test } from 'node:test'
import { watchUserActivity, whenFirstVisible } from '../src/sessionActivity.ts'

// 실제 창을 띄우지 않고도 탭 하나를 흉내 내는 클래스예요. extends는 EventTarget에 있는
// 이벤트를 듣고 전달하는 기능을 물려받겠다는 뜻이에요. visibilityState에는 두 값 중 하나만 넣을 수 있어요.
class TestPage extends EventTarget {
  visibilityState: 'visible' | 'hidden' = 'visible'
  userEvent(name: string) {
    // 브라우저가 직접 만든 이벤트를 흉내 낸다. 일반 dispatchEvent 는 isTrusted=false.
    const event = new Event(name)
    Object.defineProperty(event, 'isTrusted', { value: true })
    this.dispatchEvent(event)
  }
  // 상태를 글자로 기록한 뒤 '화면이 보이거나 숨겨졌어요'라는 사건도 전달해요.
  // 상태만 바꾸면 그 사건을 기다리고 있는 코드가 실행되지 않아요.
  show(state: 'visible' | 'hidden') {
    this.visibilityState = state
    this.dispatchEvent(new Event('visibilitychange'))
  }
}

test('터치·클릭·휠·키·입력은 세고, 화면 자동 스크롤이나 숨은 탭은 세지 않는다', () => {
  const page = new TestPage()
  let count = 0
  // 여기서 () => count++는 활동을 감지할 때마다 횟수를 1 늘리는 함수예요. 감시를 끝내는 함수는 stop에 보관해요.
  const stop = watchUserActivity(page, () => count++)
  // 모바일 일간 화면의 scrollTop 설정처럼, 브라우저가 보낸 scroll도 자동일 수 있다.
  for (const ignored of ['mousemove', 'pointermove', 'visibilitychange', 'focus', 'scroll']) page.userEvent(ignored)
  // 같은 click이라도 아래 첫 반복은 코드가 만든 입력, 다음 반복의 userEvent는 브라우저가 직접 보낸 입력을 흉내 내요.
  // 앞에서는 0이 유지되고 뒤에서 다섯 번이 돼야 해요. 숨은 뒤나 감시를 멈춘 뒤에 더 늘면 실패해요.
  const actions = ['pointerdown', 'wheel', 'keydown', 'input', 'click']
  for (const name of actions) page.dispatchEvent(new Event(name))
  assert.equal(count, 0)
  for (const name of actions) page.userEvent(name)
  assert.equal(count, actions.length)
  page.show('hidden')
  for (const name of actions) page.userEvent(name)
  page.show('visible') // 기존 /me 확인이 복귀를 맡는다. /alive 를 중복 호출하지 않는다
  assert.equal(count, actions.length)
  stop()
  for (const name of actions) page.userEvent(name)
  assert.equal(count, actions.length)
})

test('시작 시 보이면 즉시 확인하고, 숨은 탭은 처음 보일 때 한 번만 확인한다', () => {
  // 보이는 채로 시작하는 경우와 숨겨진 채로 시작하는 경우를 똑같이 따라가요.
  // 조건 ? 1 : 0은 조건이 맞으면 1을, 아니면 0을 골라 첫 확인 횟수와 비교해요.
  // 이후 두 번 노출돼도 첫 확인은 한 번뿐이에요. 다음 탭 복귀 처리는 App.tsx가 따로 맡아요.
  for (const state of ['visible', 'hidden'] as const) {
    const page = new TestPage()
    page.show(state)
    let calls = 0
    const stop = whenFirstVisible(page, () => calls++)
    assert.equal(calls, state === 'visible' ? 1 : 0)
    page.show('visible')
    page.show('hidden')
    page.show('visible')
    assert.equal(calls, 1)
    stop()
  }
  const page = new TestPage()
  page.show('hidden')
  // 보이기 전에 감시가 취소되면 시작 함수 자체가 불리지 않아야 해요. 혹시라도 불리면 assert.fail로 즉시 실패시켜요.
  const cancel = whenFirstVisible(page, () => assert.fail('닫은 탭에서 인증 확인'))
  cancel()
  page.show('visible')
})
