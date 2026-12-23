import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { normalizePlannerEntry, queuePlannerAction, takePlannerAction } from '../src/plannerLocation.ts'

function useUrl(url: string) {
  const win = new Window({ url })
  Object.assign(globalThis, { window: win })
  return win
}

afterEach(() => {
  takePlannerAction()
})

test('새 일정 바로가기 주소는 action을 지우고 한 번만 동작을 남긴다', () => {
  const win = useUrl('http://localhost/calendar?action=new-event')
  normalizePlannerEntry()
  assert.equal(win.location.pathname, '/calendar')
  assert.equal(win.location.search, '')
  assert.equal(takePlannerAction(), 'new-event')
  assert.equal(takePlannerAction(), null)
})

test('따로 쓰는 화면 주소는 끝 슬래시를 정리하고 이끼풀 예전 주소를 바꾼다', () => {
  for (const [before, after] of [['/shop/', '/shop'], ['/showcase/', '/showcase'],
    ['/kokedama/', '/kokedama'], ['/moss-ball', '/kokedama']] as const) {
    const win = useUrl('http://localhost' + before)
    normalizePlannerEntry()
    assert.equal(win.location.pathname, after)
  }
})

test('바로가기 주소가 아닌 기존 주소 정리는 그대로 동작한다', () => {
  const win = useUrl('http://localhost/tasks?week=2026-12-17')
  normalizePlannerEntry()
  assert.equal(win.location.pathname, '/task/')
  assert.equal(win.location.search, '?week=2026-12-17')
  assert.equal(takePlannerAction(), null)
})

test('설문에서 예약한 팀 화면 열기는 한 번만 꺼낸다', () => {
  queuePlannerAction('team')
  assert.equal(takePlannerAction(), 'team')
  assert.equal(takePlannerAction(), null)
})
