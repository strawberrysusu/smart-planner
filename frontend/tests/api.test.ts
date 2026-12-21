// 이 파일 한눈에 보기: api.test.ts
// 다른 탭에서 계정이 바뀌거나, 저장한 뒤 답이 늦게 도착하면 화면은 어떻게 해야 할까요?
// 먼저 src/api.ts의 login → api → send에서 실제로 요청을 보내는 fetch를 찾아보세요.
// 여기서는 fetch가 돌려줄 결과를 우리가 정해요. 예를 들어 첫 요청에 401을 줬다가 같은 회원임을 확인하면
// 다음 시도에는 200을 줘요. 실패할 상황을 일부러 만들어 두면 정말로 서버가 느려질 때까지 기다릴 필요가 없어요.
// test의 첫 부분은 확인할 약속이고, 뒤의 함수는 실제로 실행할 순서예요. assert.equal(실제 값, 기대한 값)이
// 둘의 차이를 발견하면 해당 테스트가 실패해요. 검사가 끝났다고 운영 서버의 로그인까지 확인한 건 아니에요.

// 서버와 주고받는 api()(src/api.ts)의 답 처리를 확인한다. 진짜 서버 대신 가짜 fetch 를 끼운다
import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import {
  ACCOUNT_CHANGED,
  api,
  checkAccount,
  emailLoginConfig,
  googleConnect,
  googleLink,
  googleLinkConfirm,
  isStale,
  login,
  noteUserActivity,
  requestEmailLoginCode,
  resetKeepAliveForTest,
  SCHEDULE_CHANGED,
  SESSION_ENDED,
  setAccountChangedHandler,
  setCurrentUserId,
  setRequestTimeoutMs,
  setSessionExpiredHandler,
  TIMED_OUT,
  verifyEmailLoginCode,
} from '../src/api.ts'
import { createLatest } from '../src/latest.ts'

// globalThis는 이 실행 환경에서 공통으로 쓰는 값에 접근할 때 사용해요. 진짜 fetch를 미리 기억해 뒀다가 복구해요.
const realFetch = globalThis.fetch

// 보낸 요청을 기록하고, 정해 둔 답을 돌려주는 가짜 fetch
// answer는 나중에 호출할 함수예요. 곧바로 답하거나 Promise로 잠시 뒤에 답할 수 있어요.
// sent는 보낸 순서대로 쌓이는 목록이에요. fakeFetch가 이 목록을 돌려준 뒤에도 요청하면 같은 목록에 기록이 늘어요.
// init?.headers ?? {}는 추가 정보나 머리글이 빠져 있으면 빈 객체를 쓰겠다는 뜻이에요.
function fakeFetch(answer: () => Promise<Response> | Response) {
  const sent: { url: string; headers: Record<string, string> }[] = []
  globalThis.fetch = (async (url: string, init?: { headers?: Record<string, string> }) => {
    sent.push({ url, headers: init?.headers ?? {} })
    return answer()
  }) as typeof fetch
  return sent
}

const realNow = Date.now

// 테스트마다 바꾼 시계·계정·대기 시간·통신 함수를 원래 상태로 돌려요.
// 가령 한 검사가 회원 7번으로 끝나도 다음 검사의 로그인 전 화면에 그 번호가 남지 않아야 해요.
afterEach(() => {
  globalThis.fetch = realFetch
  Date.now = realNow
  setCurrentUserId(null)
  setSessionExpiredHandler(null)
  setAccountChangedHandler(null)
  setRequestTimeoutMs(20_000)
  resetKeepAliveForTest()
})

// 주소마다 다른 답을 주는 가짜 fetch. 보낸 요청의 주소·방식·머리글·본문을 기록한다
function routeFetch(route: (url: string) => Response | Promise<Response>) {
  const sent: { url: string; method: string; headers: Record<string, string>; body: unknown }[] = []
  globalThis.fetch = (async (url: string, init?: { method?: string; headers?: Record<string, string>; body?: string }) => {
    sent.push({ url, method: init?.method ?? 'GET', headers: init?.headers ?? {}, body: init?.body && JSON.parse(init.body) })
    return route(url)
  }) as typeof fetch
  return sent
}

// await tick()은 먼저 시작한 비동기 작업이 답을 처리할 틈을 줘요. 아래에서 몇 분이 지난 상황은
// 테스트용 시계의 숫자를 바꿔서 만들어요. 10밀리초를 기다린다고 가짜 시계까지 저절로 움직이지 않아요.
const tick = () => new Promise((resolve) => setTimeout(resolve, 10))

// 이 예시에서 세어 볼 건 달력 조회 두 번과 회원 확인 한 번이에요. 중간에 같은 회원임을 확인했는데
// 바로 로그아웃해 버리면 작성하던 화면을 잃어요. 반대로 같은 요청을 무한히 반복해서도 안 돼요.
test('독립 리뷰 C14: 401 을 받아도 "나 누구야"에 같은 계정이 답하면 로그아웃하지 않고 그 요청을 한 번 다시 보낸다', async () => {
  setCurrentUserId(7)
  let expired = 0
  setSessionExpiredHandler(() => {
    expired++
  })
  let calendarCalls = 0
  const sent = routeFetch((url) => {
    if (url === '/api/auth/me') {
      return new Response(JSON.stringify({ id: 7 }), { status: 200 })
    }
    calendarCalls++
    // 첫 요청은 옛 번호표로 간 것처럼 401, 다시 보낸 요청은 200
    return calendarCalls === 1
      ? new Response(JSON.stringify({ message: '로그인이 필요합니다.' }), { status: 401 })
      : new Response(JSON.stringify({ month: '2026-12' }), { status: 200 })
  })
  const result = await api<{ month: string }>('GET', '/api/calendar?month=2026-12')
  assert.equal(result.ok, true)
  assert.equal(result.data?.month, '2026-12')
  assert.equal(expired, 0)
  assert.deepEqual(
    // map으로 각 기록에서 주소만 뽑아요. deepEqual은 배열 속의 값과 순서까지 비교해요.
    sent.map((s) => s.url),
    ['/api/calendar?month=2026-12', '/api/auth/me', '/api/calendar?month=2026-12'],
  )
})

test('401 뒤 "나 누구야"도 401 이면 그때 처음 401 의 까닭으로 로그아웃한다. 여러 401 이 겹쳐도 한 번만 묻는다', async () => {
  setCurrentUserId(7)
  const told: string[] = []
  setSessionExpiredHandler((r) => {
    told.push(r.message)
  })
  const text = '30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.'
  const sent = routeFetch((url) =>
    url === '/api/auth/me'
      ? new Response(JSON.stringify({ message: '로그인이 필요합니다.' }), { status: 401 })
      : new Response(JSON.stringify({ message: text, code: SESSION_ENDED }), { status: 401 }),
  )
  // 두 요청을 모두 시작하고 둘 다 끝날 때까지 기다려요. 두 요청이 하나의 회원 확인 결과를 공유해도
  // 각자 실패한 이유를 알려야 해요. 그래서 아래에서 /me를 보낸 횟수는 한 번, told에 담긴 문장은 두 개예요.
  await Promise.all([api('GET', '/api/calendar?month=2026-12'), api('GET', '/api/notifications', undefined, { background: true })])
  assert.equal(sent.filter((s) => s.url === '/api/auth/me').length, 1)
  assert.deepEqual(told, [text, text])
})

test('401 뒤 다른 계정이 로그인해 있으면 App 에 알리고(계정 바꾸기), 로그아웃시키지 않는다. 서버에 닿지 못하면 그대로 둔다', async () => {
  setCurrentUserId(7)
  let expired = 0
  let changed = 0
  setSessionExpiredHandler(() => {
    expired++
  })
  setAccountChangedHandler(() => {
    changed++
  })
  routeFetch((url) =>
    url === '/api/auth/me'
      ? new Response(JSON.stringify({ id: 8 }), { status: 200 })
      : new Response(JSON.stringify({ message: '로그인이 필요합니다.' }), { status: 401 }),
  )
  // 7번 회원이 쓰던 일정 '치과'를 8번 회원의 계정에 저장하면 안 돼요. 같은 401이라도 재시도하면 안 되는 경우예요.
  const other = await api('POST', '/api/schedules', { title: '치과' })
  assert.equal(other.code, ACCOUNT_CHANGED)
  assert.equal(changed, 1)
  assert.equal(expired, 0)

  routeFetch((url) => {
    if (url === '/api/auth/me') {
      throw new TypeError('Failed to fetch')
    }
    return new Response(JSON.stringify({ message: '로그인이 필요합니다.' }), { status: 401 })
  })
  const unknown = await api('GET', '/api/goals')
  assert.equal(unknown.status, 401)
  assert.equal(expired, 0)
})

// 면접 답을 쓰다가 로그인이 풀리면 곤란해요. 그렇다고 글자마다 요청하면 너무 잦아요.
// 이 예시는 서버가 알려 준 30분의 3분의 1인 10분에 상한 5분을 적용해요. 299_000은 299초를 밀리초로 쓴 값이에요.
test('Codex 3차 1번: 글을 치면 "아직 쓰고 있어요"(사람이 한 요청)를 보내고, 서버가 알려 준 시간의 3분의 1 동안은 다시 보내지 않는다', async () => {
  setCurrentUserId(7)
  let now = 1_000_000
  Date.now = () => now
  const sent = routeFetch((url) =>
    url === '/api/auth/alive'
      ? new Response(JSON.stringify({ idleSeconds: 1800 }), { status: 200 })
      : new Response('{}', { status: 200 }),
  )
  // 처음 칠 때 한 번 (서버의 시간을 모르므로 바로 묻는다)
  noteUserActivity()
  noteUserActivity()
  await tick()
  assert.deepEqual(
    sent.map((s) => s.url),
    ['/api/auth/alive'],
  )
  assert.equal(sent[0].headers['X-Planner-Background'], undefined)
  // 30분의 3분의 1 = 10분, 많아야 5분. 4분 59초 뒤에는 보내지 않는다
  now += 299_000
  noteUserActivity()
  await tick()
  assert.equal(sent.length, 1)
  // 5분이 지나면 다시 보낸다
  now += 2_000
  noteUserActivity()
  await tick()
  assert.equal(sent.length, 2)
  // 사람이 한 다른 요청(예: 저장)이 있었으면 그때부터 다시 센다
  now += 60_000
  await api('GET', '/api/interview')
  now += 299_000
  noteUserActivity()
  await tick()
  assert.equal(sent.filter((s) => s.url === '/api/auth/alive').length, 2)
  // 종 버튼의 1분 조회(background)는 사람이 한 요청이 아니므로 세지 않는다
  now += 2_000
  await api('GET', '/api/notifications', undefined, { background: true })
  noteUserActivity()
  await tick()
  assert.equal(sent.filter((s) => s.url === '/api/auth/alive').length, 3)
})

test('서버의 시간이 짧으면(시험 서버 1분) 그 3분의 1(20초)마다 보낸다. 로그인하지 않은 화면에서는 보내지 않는다', async () => {
  let now = 5_000_000
  Date.now = () => now
  const sent = routeFetch(() => new Response(JSON.stringify({ idleSeconds: 60 }), { status: 200 }))
  noteUserActivity()
  await tick()
  assert.equal(sent.length, 0)
  setCurrentUserId(7)
  noteUserActivity()
  await tick()
  now += 19_000
  noteUserActivity()
  await tick()
  assert.equal(sent.length, 1)
  now += 2_000
  noteUserActivity()
  await tick()
  assert.equal(sent.length, 2)
})

// 200은 통신이 성공했다는 신호예요. 요청한 회원 정보 대신 웹 페이지 내용이 와도 성공으로 처리한다면
// 빈 값에서 회원 정보를 꺼내려다가 실패해요. 아래 204는 애초에 내용을 주지 않기로 한 성공이에요.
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
  // release는 기다리던 Promise를 끝내는 함수로 바뀌어요. 나중에 release()를 불러야 fetch가 응답할 수 있어요.
  // 요청 시작 → 로그아웃 → 옛 회원의 응답 도착 순서를 매번 똑같이 만드는 방법이에요.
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

test('독립 리뷰 A4·C2: 사람이 누르지 않은 요청(background)에만 X-Planner-Background 를 싣는다', async () => {
  const sent = fakeFetch(() => new Response('{}', { status: 200 }))
  setCurrentUserId(7)
  await api('GET', '/api/notifications', undefined, { background: true })
  await api('GET', '/api/notifications')
  await api('POST', '/api/notifications/read', { ids: [1] })
  assert.equal(sent[0].headers['X-Planner-Background'], '1')
  assert.equal(sent[1].headers['X-Planner-Background'], undefined)
  assert.equal(sent[2].headers['X-Planner-Background'], undefined)
})

test('세션이 끝났다는 401(SESSION_ENDED)이면 서버의 까닭 문장을 App 에 넘긴다', async () => {
  setCurrentUserId(7)
  const told: { message: string; code: string }[] = []
  setSessionExpiredHandler((result) => {
    told.push(result)
  })
  const text = '30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.'
  fakeFetch(() => new Response(JSON.stringify({ message: text, code: SESSION_ENDED }), { status: 401 }))
  await api('GET', '/api/notifications', undefined, { background: true })
  assert.deepEqual(told, [{ message: text, code: SESSION_ENDED }])
})

test('독립 리뷰 C15: 답이 오지 않으면 정한 시간 뒤에 기다리기를 멈추고 실패로 끝낸다 (화면의 저장 중 잠금이 풀린다)', async () => {
  setCurrentUserId(7)
  // 검사를 위해 제한 시간을 50밀리초로 줄여요. 기다리기를 중단하면 앱 안에서 상태 0으로 표시해요.
  // 이 숫자로는 서버가 일정을 저장했는지 알 수 없어요. 재전송 시 중복 방지는 requestIds.test.ts를 보세요.
  setRequestTimeoutMs(50)
  // 연결이 멈춘 것처럼 답을 주지 않다가, 멈추라는 신호(abort)가 오면 그때 끝나는 가짜 fetch
  globalThis.fetch = ((_url: string, init?: { signal?: AbortSignal }) =>
    new Promise((_resolve, reject) => {
      init?.signal?.addEventListener('abort', () => reject(new DOMException('멈춤', 'AbortError')))
    })) as typeof fetch
  const started = Date.now()
  const result = await api('POST', '/api/schedules', { title: '치과' })
  assert.equal(result.ok, false)
  assert.equal(result.status, 0)
  assert.equal(result.code, TIMED_OUT)
  assert.match(result.message, /너무 늦어서/)
  assert.ok(Date.now() - started < 2000)
})

test('독립 리뷰 C13: 먼저 보낸 요청의 답이 늦게 오면, 이미 반영한 나중 답을 덮지 않는다', () => {
  const order = createLatest()
  const poll = order.next() // 1분 조회를 보냄 (서버가 "안 읽음 3"을 읽음)
  const read = order.next() // 그다음 읽음 처리를 보냄
  assert.equal(order.apply(read), true) // 읽음 처리의 답(0)이 먼저 옴 → 반영
  assert.equal(order.apply(poll), false) // 1분 조회의 답(3)이 늦게 옴 → 버림
  const later = order.next()
  assert.equal(order.apply(later), true) // 그 뒤의 조회는 반영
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


// 서버에 보낸 본문을 JSON.parse로 다시 읽어서, 참과 거짓이 문자열 'true'와 'false'로 바뀌지 않았는지 봐요.
// bodies.at(-1)은 가장 최근에 저장한 요청 한 건을 꺼내요.
test('로그인 유지 선택을 서버에 true 또는 false 불리언으로 보낸다', async () => {
  const bodies: unknown[] = []
  globalThis.fetch = async (url, init) => {
    assert.equal(url, '/api/auth/login')
    assert.equal(init?.method, 'POST')
    bodies.push(JSON.parse(String(init?.body)))
    return Response.json({ id: 7 })
  }
  for (const rememberMe of [true, false]) {
    const result = await login('example@example.com', 'example', rememberMe)
    assert.equal(result.ok, true)
    assert.deepEqual(bodies.at(-1), { email: 'example@example.com', password: 'example', rememberMe })
  }
})

const connectPath = '/api/auth/google/connect'
const linkPath = '/api/auth/google/link'
const linkConfirmPath = '/api/auth/google/link/confirm'
const differentEmail = {
  code: 'GOOGLE_DIFFERENT_EMAIL', message: '현재 계정의 비밀번호를 확인해 주세요.',
  linkTicket: 'mock-link', email: 'other@example.test',
}

test('Google connect는 기존 이메일 계정과 가입 티켓, 로그인 유지 여부를 보내고 회원 정보를 받는다', async () => {
  const user = { id: 7, email: 'planner@naver.com', nickname: '플래너', situation: null, useType: null }
  const sent = routeFetch(() => Response.json(user))
  for (const rememberMe of [true, false]) {
    const result = await googleConnect('mock-signup', user.email, 'example', rememberMe)
    assert.equal(result.ok, true)
    assert.equal(result.status, 200)
    assert.deepEqual(result.data, user)
    const request = sent.at(-1)!
    assert.equal(request.url, connectPath)
    assert.equal(request.method, 'POST')
    assert.equal(request.headers['X-Requested-With'], 'fetch')
    assert.equal(request.headers['X-Planner-User'], undefined)
    assert.deepEqual(request.body, { signupTicket: 'mock-signup', email: user.email, password: 'example', rememberMe })
  }
  assert.equal(sent.length, 2)
})

test('Google connect는 회원 정보가 빠진 응답을 성공으로 보지 않는다', async () => {
  for (const response of [new Response(null), Response.json({ id: 7 }), new Response(null, { status: 204 })]) {
    fakeFetch(() => response)
    const result = await googleConnect('mock-signup', 'planner@naver.com', 'example', false)
    assert.equal(result.ok, false)
    assert.equal(result.data, null)
  }
})

test('공개 인증 경로 connect의 401은 기존 세션 확인·로그아웃·재전송을 하지 않는다', async () => {
  setCurrentUserId(7)
  let expired = false
  setSessionExpiredHandler(() => { expired = true })
  const sent = fakeFetch(() => Response.json({ code: 'GOOGLE_PASSWORD_INVALID' }, { status: 401 }))
  const result = await googleConnect('mock-signup', 'planner@naver.com', 'example', false)
  assert.equal(result.status, 401)
  assert.equal(result.code, 'GOOGLE_PASSWORD_INVALID')
  assert.deepEqual(sent.map(s => s.url), [connectPath])
  assert.equal(expired, false)
})

test('설정에서 다른 이메일의 Google 연결은 티켓을 받고 현재 회원의 비밀번호로 확인한다', async () => {
  setCurrentUserId(7)
  const sent = routeFetch(url => url === linkPath
    ? Response.json(differentEmail, { status: 409 }) : new Response(null, { status: 204 }))
  const { code, message, linkTicket, email } = differentEmail
  const result = await googleLink('mock-credential')
  assert.deepEqual(result, { ok: false, status: 409, data: null, code, message, challenge: { linkTicket, email } })
  const confirmed = await googleLinkConfirm(linkTicket, 'example')
  assert.deepEqual(confirmed, { ok: true, status: 204, data: null, message: '', code: '' })
  assert.deepEqual(sent.map(s => [s.method, s.url, s.body]), [
    ['POST', linkPath, { credential: 'mock-credential' }],
    ['POST', linkConfirmPath, { linkTicket, password: 'example' }],
  ])
  assert.ok(sent.every(s => s.headers['X-Planner-User'] === '7' && s.headers['X-Requested-With'] === 'fetch'))
})

test('다른 이메일의 연결 요청은 POST link 409와 온전한 응답에서만 인정한다', async () => {
  setCurrentUserId(7)
  for (const data of [
    { ...differentEmail, linkTicket: undefined }, { ...differentEmail, linkTicket: ' ' },
    { ...differentEmail, email: undefined }, { ...differentEmail, email: 'invalid' },
    { ...differentEmail, message: undefined }, { ...differentEmail, code: 'GOOGLE_LINK_REQUIRED' },
  ]) {
    fakeFetch(() => Response.json(data, { status: 409 }))
    assert.equal((await googleLink('mock-credential')).challenge, undefined)
  }
  fakeFetch(() => Response.json(differentEmail, { status: 400 }))
  assert.equal((await googleLink('mock-credential')).challenge, undefined)
  fakeFetch(() => Response.json(differentEmail, { status: 409 }))
  assert.equal((await api('GET', linkPath)).challenge, undefined)
  for (const path of ['/api/auth/google/login', connectPath, linkConfirmPath, '/api/settings']) {
    assert.equal((await api('POST', path, {})).challenge, undefined)
  }
})

test('link/confirm은 회원 번호 없이 전송하지 않고 204가 아닌 응답은 성공으로 보지 않는다', async () => {
  const sent = fakeFetch(() => new Response(null, { status: 200 }))
  assert.equal((await googleLinkConfirm('mock-link', 'example')).ok, false)
  assert.equal(sent.length, 0)
  setCurrentUserId(7)
  assert.equal((await googleLinkConfirm('mock-link', 'example')).ok, false)
  assert.equal(sent.length, 1)
})

test('link/confirm의 401은 세션을 확인하되 같은 회원이어도 티켓과 비밀번호를 다시 보내지 않는다', async () => {
  setCurrentUserId(7)
  const expired: string[] = []
  setSessionExpiredHandler(result => expired.push(result.code))
  for (const active of [true, false]) {
    const sent = routeFetch(url => url === '/api/auth/me' && active
      ? Response.json({ id: 7 }) : Response.json({ code: SESSION_ENDED }, { status: 401 }))
    const result = await googleLinkConfirm('mock-link', 'example')
    assert.equal(result.status, 401)
    assert.deepEqual(sent.map(s => s.url), [linkConfirmPath, '/api/auth/me'])
    assert.equal(sent[1].body, undefined)
    assert.deepEqual(expired, active ? [] : [SESSION_ENDED])
  }
})

test('이메일 인증번호 로그인 API는 본문을 보내고 공개 인증 경로의 401을 세션 종료로 알리지 않는다', async () => {
  setCurrentUserId(7)
  let expired = false
  setSessionExpiredHandler(() => { expired = true })
  const user = { id: 7, email: 'planner@example.test', nickname: '플래너', situation: null, useType: null }
  const sent = routeFetch(url => {
    if (url === '/api/auth/email-login/config') return Response.json({ enabled: true, message: 'ok' })
    if (url === '/api/auth/email-login/request') return Response.json({ message: 'sent' })
    if (url === '/api/auth/email-login/verify') return Response.json(user)
    return Response.json({}, { status: 500 })
  })
  const config = await emailLoginConfig()
  const requested = await requestEmailLoginCode('planner@example.test')
  const verified = await verifyEmailLoginCode('planner@example.test', '012345', true)
  assert.equal(config.data?.enabled, true)
  assert.equal(requested.ok, true)
  assert.deepEqual(verified.data, user)
  assert.deepEqual(sent.map(({ method, url, body, headers }) => [method, url, body, headers['X-Requested-With']]), [
    ['GET', '/api/auth/email-login/config', undefined, 'fetch'],
    ['POST', '/api/auth/email-login/request', { email: 'planner@example.test' }, 'fetch'],
    ['POST', '/api/auth/email-login/verify', { email: 'planner@example.test', code: '012345', rememberMe: true }, 'fetch'],
  ])
  for (const call of [
    () => emailLoginConfig(),
    () => requestEmailLoginCode('planner@example.test'),
    () => verifyEmailLoginCode('planner@example.test', '012345', false),
  ]) {
    const attempts = fakeFetch(() => Response.json({ message: '인증 실패' }, { status: 401 }))
    const failed = await call()
    assert.equal(failed.status, 401)
    assert.equal(attempts.length, 1)
  }
  assert.equal(expired, false)
})

test('시작·복귀 /me는 기기 로그인을 복원하고, 다른 탭 알림·계정 충돌은 자동 확인으로 보낸다', async () => {
  const sent = fakeFetch(() => Response.json({ id: 7 }))
  for (const reason of ['startup', 'visible', 'broadcast', 'conflict'] as const) await checkAccount(reason)
  assert.ok(sent.every(({ url }) => url === '/api/auth/me'))
  assert.deepEqual(sent.map(({ headers }) => headers['X-Planner-Background']), [undefined, undefined, '1', '1'])
})

// 서버가 잠시 응답하지 못할 때 키를 누를 때마다 재시도하지 않도록 해요.
// 29,999밀리초는 30초에 1밀리초 모자라요. 시간이 충분히 지나도 자동 조회만으로는 실제 사용으로 치지 않아요.
test('실패한 초기 활동 갱신은 30초간 재시도하지 않고, 자동 조회 자체는 갱신을 재시도하지 않는다', async () => {
  setCurrentUserId(7)
  let now = 1_000_000
  Date.now = () => now
  const sent = routeFetch((url) => url === '/api/auth/alive' ? new Response('', { status: 503 }) : Response.json({}))
  noteUserActivity()
  await tick()
  now += 29_999
  noteUserActivity()
  assert.equal(sent.length, 1)
  now += 30 * 60_000
  await api('GET', '/api/notifications', undefined, { background: true })
  assert.deepEqual(sent.map(({ url }) => url), ['/api/auth/alive', '/api/notifications'])
  noteUserActivity()
  await tick()
  assert.equal(sent.at(-1)?.url, '/api/auth/alive')
})

test('API errors preserve the request ID and structured validation details', async () => {
  const details = [{ field: 'title', message: '목표를 입력해 주세요.' }]
  fakeFetch(() => Response.json({ requestId: 'trace-a', code: 'BAD_REQUEST', message: details[0].message, details }, { status: 400 }))
  const result = await api('POST', '/api/goals', {})
  assert.equal(result.requestId, 'trace-a')
  assert.equal(result.code, 'BAD_REQUEST')
  assert.deepEqual(result.details, details)
})
