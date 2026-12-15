import assert from 'node:assert/strict'
import { test } from 'node:test'
import { watchUserActivity, whenFirstVisible } from '../src/sessionActivity.ts'

class TestPage extends EventTarget {
  visibilityState: 'visible' | 'hidden' = 'visible'
  userEvent(name: string) {
    const event = new Event(name)
    Object.defineProperty(event, 'isTrusted', { value: true })
    this.dispatchEvent(event)
  }
  show(state: 'visible' | 'hidden') {
    this.visibilityState = state
    this.dispatchEvent(new Event('visibilitychange'))
  }
}

test('터치·클릭·휠·키·입력은 세고, 화면 자동 스크롤이나 숨은 탭은 세지 않는다', () => {
  const page = new TestPage()
  let count = 0
  const stop = watchUserActivity(page, () => count++)
  for (const ignored of ['mousemove', 'pointermove', 'visibilitychange', 'focus', 'scroll']) page.userEvent(ignored)
  const actions = ['pointerdown', 'wheel', 'keydown', 'input', 'click']
  for (const name of actions) page.dispatchEvent(new Event(name))
  assert.equal(count, 0)
  for (const name of actions) page.userEvent(name)
  assert.equal(count, actions.length)
  page.show('hidden')
  for (const name of actions) page.userEvent(name)
  page.show('visible')
  assert.equal(count, actions.length)
  stop()
  for (const name of actions) page.userEvent(name)
  assert.equal(count, actions.length)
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
