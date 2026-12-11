import assert from 'node:assert/strict'
import { test } from 'node:test'
import { watchUserActivity, whenFirstVisible } from '../src/sessionActivity.ts'

class TestPage extends EventTarget {
  visibilityState: 'visible' | 'hidden' = 'visible'
  userEvent(name: string) {
    // 브라우저가 직접 만든 이벤트를 흉내 낸다. 일반 dispatchEvent 는 isTrusted=false.
    const event = new Event(name)
    Object.defineProperty(event, 'isTrusted', { value: true })
    this.dispatchEvent(event)
  }
  show(state: 'visible' | 'hidden') {
    this.visibilityState = state
    this.dispatchEvent(new Event('visibilitychange'))
  }
}

test('보이는 탭의 실제 클릭·키·입력·스크롤만 센다. 가만히 있거나 리스너를 제거하면 갱신하지 않는다', () => {
  const page = new TestPage()
  let count = 0
  const stop = watchUserActivity(page, () => count++)
  for (const ignored of ['mousemove', 'pointermove', 'visibilitychange', 'focus']) page.userEvent(ignored)
  page.dispatchEvent(new Event('input'))
  assert.equal(count, 0)
  for (const name of ['pointerdown', 'keydown', 'input', 'scroll']) page.userEvent(name)
  assert.equal(count, 4)
  page.show('hidden')
  page.userEvent('keydown')
  page.userEvent('scroll')
  page.show('visible') // 기존 /me 확인이 복귀를 맡는다. /alive 를 중복 호출하지 않는다
  assert.equal(count, 4)
  stop()
  page.userEvent('pointerdown')
  assert.equal(count, 4)
})

test('시작 시 보이면 즉시 확인하고, 숨은 탭은 처음 보일 때 한 번만 확인한다', () => {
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
  const cancel = whenFirstVisible(page, () => assert.fail('닫은 탭에서 인증 확인'))
  cancel()
  page.show('visible')
})
