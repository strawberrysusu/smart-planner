// 서버와 주고받는 api()(src/api.ts)의 답 처리를 확인한다. 진짜 서버 대신 가짜 fetch 를 끼운다
import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import {
  ACCOUNT_CHANGED,
  api,
  isStale,
  SCHEDULE_CHANGED,
  setAccountChangedHandler,
  setCurrentUserId,
  setSessionExpiredHandler,
} from '../src/api.ts'

const realFetch = globalThis.fetch

// 보낸 요청을 기록하고, 정해 둔 답을 돌려주는 가짜 fetch
function fakeFetch(answer: () => Promise<Response> | Response) {
  const sent: { url: string; headers: Record<string, string> }[] = []
  globalThis.fetch = (async (url: string, init?: { headers?: Record<string, string> }) => {
    sent.push({ url, headers: init?.headers ?? {} })
    return answer()
  }) as typeof fetch
  return sent
}

afterEach(() => {
  globalThis.fetch = realFetch
  setCurrentUserId(null)
  setSessionExpiredHandler(null)
  setAccountChangedHandler(null)
})

test('Codex 12번: 성공 번호(200)인데 JSON 이 아니면(예: 화면 파일 HTML) 실패로 본다', async () => {
  fakeFetch(() => new Response('<!doctype html><html></html>', { status: 200 }))
  const result = await api('POST', '/api/auth/signup', {})
  assert.equal(result.ok, false)
  assert.equal(result.message, '서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.')
})

test('내용이 없는 성공(204)은 성공이다', async () => {
  fakeFetch(() => new Response(null, { status: 204 }))
  const result = await api('POST', '/api/auth/logout')
  assert.equal(result.ok, true)
  assert.equal(result.data, null)
})

test('이 탭의 회원 번호를 X-Planner-User 머리글로 싣는다 (로그인 전에는 싣지 않는다)', async () => {
  const sent = fakeFetch(() => new Response('{}', { status: 200 }))
  await api('GET', '/api/calendar?month=2026-12')
  setCurrentUserId(7)
  await api('GET', '/api/calendar?month=2026-12')
  assert.equal(sent[0].headers['X-Planner-User'], undefined)
  assert.equal(sent[1].headers['X-Planner-User'], '7')
  assert.equal(sent[1].headers['X-Requested-With'], 'fetch')
})

test('Codex 1번: 409 ACCOUNT_CHANGED 를 받으면 App 에 알린다', async () => {
  setCurrentUserId(7)
  let told = 0
  setAccountChangedHandler(() => {
    told++
  })
  fakeFetch(() => new Response(JSON.stringify({ message: '다른 탭에서 계정이 바뀌었습니다.', code: ACCOUNT_CHANGED }), { status: 409 }))
  const result = await api('POST', '/api/schedules', {})
  assert.equal(result.ok, false)
  assert.equal(result.code, ACCOUNT_CHANGED)
  assert.equal(told, 1)
})

test('Codex 20번: 기다리는 사이 이 탭의 계정이 바뀌면(로그아웃 등) 늦게 온 답은 쓰지 않는다', async () => {
  setCurrentUserId(7)
  let expired = 0
  setSessionExpiredHandler(() => {
    expired++
  })
  let release: () => void = () => {}
  const waiting = new Promise<void>((resolve) => {
    release = resolve
  })
  fakeFetch(async () => {
    await waiting
    return new Response(JSON.stringify({ id: 7, nickname: '늦은 답' }), { status: 200 })
  })
  const pending = api('PUT', '/api/settings/nickname', { nickname: '늦은 답' })
  // 답이 오기 전에 로그아웃했다
  setCurrentUserId(null)
  release()
  const result = await pending
  assert.equal(result.ok, false)
  assert.equal(result.data, null)
  assert.equal(result.code, ACCOUNT_CHANGED)
  assert.equal(expired, 0)
})

test('쓰는 도중 401 이면 로그인이 풀린 것으로 알리지만, 로그인 확인(me)의 401 은 알리지 않는다', async () => {
  setCurrentUserId(7)
  let expired = 0
  setSessionExpiredHandler(() => {
    expired++
  })
  fakeFetch(() => new Response(JSON.stringify({ message: '로그인이 필요합니다.' }), { status: 401 }))
  await api('GET', '/api/auth/me')
  assert.equal(expired, 0)
  const result = await api('GET', '/api/calendar?month=2026-12')
  assert.equal(expired, 1)
  assert.equal(result.message, '로그인이 필요합니다.')
})

test('서버에 닿지 못하면 상태 0 과 안내 문장', async () => {
  fakeFetch(() => Promise.reject(new TypeError('Failed to fetch')))
  const result = await api('GET', '/api/auth/me')
  assert.equal(result.status, 0)
  assert.equal(result.message, '서버에 연결할 수 없습니다.')
})

test('독립 리뷰 B2·C1: 일정 고치기의 409(다른 화면에서 바뀜)와 404 는 "화면이 낡음"이라 다시 받아 오고, 계정이 바뀐 409 는 아니다', async () => {
  setCurrentUserId(7)
  fakeFetch(() => new Response(JSON.stringify({ message: '다른 화면에서 이 일정이 바뀌어서 저장하지 않았어요.', code: SCHEDULE_CHANGED }), { status: 409 }))
  const changed = await api('PUT', '/api/schedules/3', { revision: 0 })
  assert.equal(changed.code, SCHEDULE_CHANGED)
  assert.equal(isStale(changed, [404, 409]), true)
  assert.equal(isStale({ status: 404, code: '' }, [404, 409]), true)
  // 계정이 바뀐 409 는 App 이 화면 전체를 새로 그리므로 이 화면의 "다시 받아 오기"는 하지 않는다
  assert.equal(isStale({ status: 409, code: ACCOUNT_CHANGED }, [404, 409]), false)
  // 입력이 틀린 400 은 낡은 것이 아니다 (고치기 칸을 닫지 않는다)
  assert.equal(isStale({ status: 400, code: '' }, [404, 409]), false)
})

test('스프링이 만든 오류(timestamp 가 있음)의 문장은 쓰지 않는다', async () => {
  fakeFetch(() => new Response(JSON.stringify({ timestamp: 'x', status: 500, message: 'NullPointerException' }), { status: 500 }))
  const result = await api('GET', '/api/settings')
  assert.equal(result.message, '요청을 처리하지 못했습니다.')
})
