// 이 파일 한눈에 보기: api.ts
//
// 화면과 서버가 주고받는 요청과 응답을 한곳에서 다뤄요. API는 서로 어떤 주소로 어떤 값을 주고받을지 정한 약속이에요.
// 처음에는 'function login('을 검색해 보세요. LoginForm이 email, password, rememberMe를 건네면
// login → api<User> → send → fetch 순서로 들어가요. 서버 쪽은 auth/AuthController.java의 login으로 이어져요.
// 돌아오는 길에는 서버가 보낸 글자(JSON)를 읽고, 성공 여부·상태 번호·결과·안내 문장·오류 종류를 한 묶음으로 돌려줘요.
//
// 예를 들어 401은 응답을 받았지만 인증이 안 된 경우예요. 0은 서버에서 보낸 HTTP 번호가 아니에요.
// 네트워크가 끊기는 등 응답을 제대로 받지 못한 경우를 화면 안에서 구별하는 값이에요. 응답을 못 받아도
// 서버 작업은 완료됐을 수 있어요. 일정 저장을 다시 시도할 때 requestIds.ts에서 같은 요청 번호를 쓰는 이유예요.

// 서버와 주고받는 일을 한 곳에 모은 파일. 보통 api()에서 시작해요. 아래 확인용 checkLoginAgain은 fetch를 직접 불러요.

// 서버가 돌려주는 회원 정보.
// situation 과 useType 이 null 이면 아직 설문을 하지 않은 회원이다
import { clearSettingsProof, expireSettingsProof, settingsHeader } from './settingsProof.ts'
import { tr, trServer } from './i18n.ts'
import { beginNetworkRequest, isOnline, SLOW_REQUEST_MS } from './networkStatus.ts'

export type User = {
  id: number
  email: string
  nickname: string
  timezone?: import('./settingsPreferences.ts').TimeZoneId
  situation: string | null
  useType: string | null
}

export type GoogleLinkChallenge = { linkTicket: string; email: string }
export type GoogleSignupChallenge = { signupTicket: string; email: string }
export type GoogleChoiceChallenge = { choiceTicket: string; email: string; alternateEmail: string }
export type GoogleAccountChoice = 'primary' | 'alternate'

// api() 가 돌려주는 결과
// T는 요청마다 달라질 자료형을 채울 자리예요. ApiResult<User>라면 data에 User나 null이 올 수 있어요.
// 204 응답은 성공해도 비어 있어요. ok를 먼저 보고, 회원 정보가 필요한 곳에서만 data도 확인해요.
export type ApiResult<T> = {
  ok: boolean // 성공했는지
  status: number // 상태 코드 (200, 401 ...). 서버에 닿지 못했으면 0
  data: T | null // 성공했을 때 서버가 준 값
  challenge?: GoogleLinkChallenge | GoogleSignupChallenge | GoogleChoiceChallenge
  message: string // 실패했을 때 화면에 보여 줄 문장 (고른 언어로 바뀐 글자)
  requestId?: string
  details?: { field: string; message: string }[]
  serverText?: string // 서버가 보낸 한국어 원문. "이메일 때문인지"처럼 문장을 보고 판단할 때는 언어가 바뀌어도 같은 이 값을 본다
  code: string // 실패한 까닭을 나타내는 짧은 이름 (예: ACCOUNT_CHANGED). 없으면 빈 글자
}

// 서버가 "다른 탭에서 계정이 바뀌었다"고 알려 줄 때 쓰는 이름 (서버의 AccountMatchInterceptor 와 같아야 한다)
export const ACCOUNT_CHANGED = 'ACCOUNT_CHANGED'

// 서버가 "다른 화면에서 이 일정이 바뀌었다"(판 번호가 다름)고 알려 줄 때 쓰는 이름 (서버의 CalendarRuleException 과 같아야 한다)
export const SCHEDULE_CHANGED = 'SCHEDULE_CHANGED'

// 실패한 까닭이 "이 화면이 낡아서"인지. staleStatuses = 그 요청에서 "낡았다"는 뜻인 상태 코드들 (예: 404, 409).
// 계정이 바뀐 409(ACCOUNT_CHANGED)는 App 이 화면 전체를 새로 그리므로 여기서는 낡은 것으로 치지 않는다
export function isStale(result: { status: number; code: string }, staleStatuses: number[]) {
  return staleStatuses.includes(result.status) && result.code !== ACCOUNT_CHANGED
}

// 이 탭의 화면이 몇 번 회원의 화면인지. 로그인하지 않았으면 null.
// 모든 요청에 X-Planner-User 머리글로 실어 보낸다. 같은 브라우저의 다른 탭에서 계정이 바뀌면
// 서버가 세션의 회원 번호와 달라진 것을 알아채고 409 로 돌려보낸다 (그 요청은 저장되지 않는다)
let currentUserId: number | null = null

// App 이 로그인·로그아웃·계정 바꾸기 때 부른다
// 이 숫자는 화면이 어떤 회원이라고 생각하는지 표시해요. 서버가 로그인 정보를 직접 확인한 뒤 서로 비교해요.
// 다른 탭에서 계정을 바꾼 경우 예전 회원의 입력이 새 회원의 일정으로 들어가지 않게 하는 장치예요.
export function setCurrentUserId(id: number | null) {
  if (id === null || id !== currentUserId) clearSettingsProof()
  currentUserId = id
}

export function getCurrentUserId() {
  return currentUserId
}

// 서버가 "이 세션은 끝났다"(30분 동안 쓰지 않음, 다른 곳에서 비밀번호가 바뀜)고 알려 줄 때 쓰는 이름
// (서버의 LoginCheckInterceptor 와 같아야 한다). 이때는 서버가 보낸 까닭 문장을 로그인 화면에 보여 준다
export const SESSION_ENDED = 'SESSION_ENDED'

// 로그인이 풀렸을 때 부를 함수. App 이 등록해 둔다. result = 401 답 (message, code 로 까닭을 알 수 있다)
let onSessionExpired: ((result: { message: string; code: string }) => void) | null = null

export function setSessionExpiredHandler(handler: ((result: { message: string; code: string }) => void) | null) {
  onSessionExpired = handler
}

// api() 의 덧붙임 설정. background = 사람이 누르지 않은 요청 (종 버튼의 1분 조회 등).
// 이런 요청에는 X-Planner-Background 머리글을 붙인다. 서버는 이 요청으로 "마지막으로 쓴 시각"을 늘리지 않아서,
// 기기 로그인 유지를 끄면 30분간 조작이 없을 때 다시 로그인이 필요해요. 유지 중이면 기기 인증으로 복원될 수 있어요.
export type ApiOptions = {
  background?: boolean
}

// 다른 탭에서 계정이 바뀌었다는 답(409 ACCOUNT_CHANGED)을 받았을 때 부를 함수. App 이 등록해 둔다
let onAccountChanged: (() => void) | null = null

export function setAccountChangedHandler(handler: (() => void) | null) {
  onAccountChanged = handler
}

// 답을 기다리는 가장 긴 시간 (20초). 이보다 늦으면 기다리기를 멈추고 실패로 끝낸다.
// 휴대폰이 지하철에서 연결이 멈추면 답이 몇 분씩 오지 않아서, 그동안 저장 중(busy)으로 잠긴 화면을 아무것도 누를 수 없었다 (독립 리뷰 C15)
let requestTimeoutMs = 20_000

// 자동 테스트가 기다리는 시간을 짧게 바꿀 때 쓴다
export function setRequestTimeoutMs(ms: number) {
  requestTimeoutMs = ms
}

// 기다리기를 멈췄을 때의 이름과 안내. 서버는 이미 저장했을 수도 있어서, 다시 하기 전에 확인하라고 알려 준다
export const TIMED_OUT = 'TIMED_OUT'
export const OFFLINE = 'OFFLINE'
const TIMED_OUT_MESSAGE = '응답이 너무 늦어서 기다리기를 멈췄어요. 저장하던 중이었다면 새로고침해서 저장됐는지 확인한 뒤 다시 해 주세요.'

function offlineResult<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE'): ApiResult<T> {
  return {
    ok: false,
    status: 0,
    data: null,
    message: method === 'GET'
      ? tr('오프라인 상태예요. 연결이 돌아오면 다시 불러와 주세요.')
      : tr('오프라인 상태라 저장하지 못했어요. 입력한 내용은 그대로 두었어요. 연결이 돌아오면 다시 시도해 주세요.'),
    code: OFFLINE,
  }
}

// 요청을 보낸 뒤 이 탭에서 로그아웃하거나 다른 계정으로 바뀌었으면, 늦게 온 답은 예전 계정의 것이라 쓰지 않는다
function staleResult<T>(): ApiResult<T> {
  return {
    ok: false,
    status: 409,
    data: null,
    message: tr('계정이 바뀌어서 예전 화면의 요청 결과는 쓰지 않았습니다.'),
    code: ACCOUNT_CHANGED,
  }
}

// 사람이 한 요청(background 가 아닌 요청)을 마지막으로 보낸 때 (Date.now() 밀리초).
// 서버는 이런 요청을 받을 때마다 30분 로그아웃 시계를 처음부터 다시 센다
let lastUserRequestAt = 0

// 서버 요청 없이 클릭·스크롤하거나 긴 글을 쓰는 중에도 세션이 풀리지 않게 한다.
// 실제 조작 시 사람이 한 요청이 한동안 없었으면 GET /api/auth/alive 를 한 번 보낸다.
// 서버가 알려 준 시간(30분)의 3분의 1, 많아야 5분에 한 번만 보낸다. 이미 로그인이 풀렸으면 이 요청이 401 을 받아 로그인 화면으로 간다
const KEEP_ALIVE_MAX_MS = 5 * 60_000
let keepAliveEveryMs = KEEP_ALIVE_MAX_MS
// 서버의 시간을 아직 모르면 처음 칠 때 바로 한 번 묻는다. 묻다가 실패하면 30초 뒤에 다시
let keepAliveKnown = false
let keepAliveTriedAt = 0
let keepAliveSending = false

// 키를 열 번 눌렀다고 열 번 통신하지 않아요. 지금 시각에서 지난번 요청 시각을 빼서 간격을 확인해요.
// Date.now()는 밀리초 단위예요. 서버가 초 단위로 준 값에 1000을 곱하면 단위가 같아져요.
export function noteUserActivity() {
  if (currentUserId === null || keepAliveSending) {
    return
  }
  const now = Date.now()
  const waitMore = keepAliveKnown ? now - lastUserRequestAt < keepAliveEveryMs : now - keepAliveTriedAt < 30_000
  if (waitMore) {
    return
  }
  keepAliveSending = true
  keepAliveTriedAt = now
  api<{ idleSeconds: number }>('GET', '/api/auth/alive').then((result) => {
    keepAliveSending = false
    const seconds = result.data?.idleSeconds
    if (result.ok && typeof seconds === 'number' && seconds > 0) {
      keepAliveEveryMs = Math.min(KEEP_ALIVE_MAX_MS, (seconds * 1000) / 3)
      keepAliveKnown = true
    }
  })
}

// 자동 테스트가 처음 상태로 되돌릴 때 쓴다
export function resetKeepAliveForTest() {
  lastUserRequestAt = 0
  keepAliveEveryMs = KEEP_ALIVE_MAX_MS
  keepAliveKnown = false
  keepAliveTriedAt = 0
  keepAliveSending = false
}

// ---------- 401 을 받았을 때 정말 로그인이 풀렸는지 한 번 더 묻기 (독립 리뷰 C14) ----------
// 비밀번호를 바꾸는 순간 서버는 그 세션의 번호표(쿠키)를 새것으로 바꾼다. 바로 그때 같은 브라우저의 다른 탭이 옛 번호표로 보낸
// 요청은 401 을 받는데, 예전에는 그 401 하나로 그 탭을 로그아웃시켰다 (로그인은 살아 있는데).
// 이제는 "나 누구야"(/api/auth/me)를 물어서
// - 같은 계정이 로그인해 있으면(same) 로그아웃하지 않고 그 요청을 한 번만 다시 보낸다.
//   401 은 서버의 문지기가 컨트롤러 전에 돌려보낸 답이라 서버에서 아무 일도 일어나지 않았으므로, 다시 보내도 두 번 저장되지 않는다
// - 아무도 로그인해 있지 않으면(none) 그때 로그인 화면으로 보낸다 (처음 401 의 까닭 문장과 함께)
// - 다른 계정이 로그인해 있으면(other) App 이 그 계정 화면으로 바꾼다
// - 서버에 닿지 못하면(unknown) 화면을 그대로 둔다
// 401 이 여러 개 겹쳐 와도 묻는 것은 한 번이다 (같은 답을 나눠 쓴다)
type LoginCheck = 'same' | 'other' | 'none' | 'unknown'
let checkingLogin: Promise<LoginCheck> | null = null

// 여러 요청이 거의 동시에 401을 받아도 checkingLogin에 담아 둔 같은 확인 결과를 기다려요.
// 이 확인은 send 경로를 다시 타지 않고 직접 fetch해요. 결과를 알 수 없는 unknown을 로그아웃으로 단정하지 않아요.
function checkLoginAgain(background: boolean): Promise<LoginCheck> {
  if (checkingLogin === null) {
    const askedFor = currentUserId
    checkingLogin = (async (): Promise<LoginCheck> => {
      try {
        const headers: Record<string, string> = { 'X-Requested-With': 'fetch' }
        if (background) {
          headers['X-Planner-Background'] = '1'
        }
        const response = await fetch('/api/auth/me', { headers })
        if (response.status === 401) {
          return 'none'
        }
        if (!response.ok) {
          return 'unknown'
        }
        const user = JSON.parse(await response.text()) as { id?: unknown }
        return user.id === askedFor ? 'same' : 'other'
      } catch {
        return 'unknown'
      }
    })().finally(() => {
      checkingLogin = null
    })
  }
  return checkingLogin
}

// 로그인 상태와 상관없이 쓰는 주소. 이 주소들의 401 은 "로그인이 풀렸다"는 뜻이 아니다 (틀린 비밀번호, 이미 로그아웃함 등)
function isAuthPath(path: string) {
  return path === '/api/auth/login' || path === '/api/auth/me' || path === '/api/auth/logout' || path === '/api/auth/signup'
    || path === '/api/auth/signup/verify'
    || path === '/api/auth/google/login' || path === '/api/auth/google/confirm' || path === '/api/auth/google/signup'
    || path === '/api/auth/google/choose' || path === '/api/auth/google/connect'
    || path === '/api/auth/email-login/config' || path === '/api/auth/email-login/request'
    || path === '/api/auth/email-login/verify'
}

// 세 값을 { email, password, rememberMe }라는 객체로 묶어요. 아래 send에서 JSON.stringify가 전송할 문자열로 바꿔요.
// 실제 비밀번호와 쿠키는 개발자 도구에서 복사해 채팅이나 깃허브에 올리지 마세요.
export function login(email: string, password: string, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/login', { email, password, rememberMe })
}

export function emailLoginConfig() {
  return api<{ enabled: boolean; message: string }>('GET', '/api/auth/email-login/config', undefined, { background: true })
}

export function requestEmailLoginCode(email: string) {
  return api<{ message: string }>('POST', '/api/auth/email-login/request', { email })
}

export function verifyEmailLoginCode(email: string, code: string, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/email-login/verify', { email, code, rememberMe })
}

export function requestSignupCode(email: string, password: string, nickname: string) {
  return api<{ message: string }>('POST', '/api/auth/signup', { email, password, nickname })
}

export function verifySignupCode(email: string, code: string) {
  return api<User>('POST', '/api/auth/signup/verify', { email, code })
}

export type GooglePurpose = 'login' | 'link' | 'pair' | 'reauth'

export function googleConfig() {
  return api<{ enabled: boolean; clientId: string | null }>('GET', '/api/auth/google/config', undefined, { background: true })
}

export function googleStatus() {
  return api<{ linked: boolean }>('GET', '/api/auth/google/status', undefined, { background: true })
}

export function googleNonce(purpose: GooglePurpose) {
  return api<{ nonce: string }>('POST', '/api/auth/google/nonce', purpose === 'login' ? { purpose, prepare: true } : { purpose })
}

export function googleLogin(credential: string, rememberMe: boolean, preparedNonce?: string) {
  return api<User>('POST', '/api/auth/google/login', { credential, rememberMe, preparedNonce })
}

export function googleChoose(choiceTicket: string, account: GoogleAccountChoice, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/google/choose', { choiceTicket, account, rememberMe })
}

export function googleConfirm(linkTicket: string, password: string, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/google/confirm', { linkTicket, password, rememberMe })
}

export function googleSignup(signupTicket: string, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/google/signup', { signupTicket, rememberMe })
}

export async function googleConnect(signupTicket: string, email: string, password: string, rememberMe: boolean) {
  const result = await api<User>('POST', '/api/auth/google/connect', { signupTicket, email, password, rememberMe })
  const user = result.data
  if (result.ok && (result.status !== 200 || !user || !Number.isSafeInteger(user.id)
    || typeof user.email !== 'string' || typeof user.nickname !== 'string')) {
    return invalidResponse<User>(result.status)
  }
  return result
}

export function googleLink(credential: string) {
  return api<null>('POST', '/api/auth/google/link', { credential })
}

export async function googleLinkConfirm(linkTicket: string, password: string): Promise<ApiResult<null>> {
  if (currentUserId === null) {
    return { ok: false, status: 401, data: null, message: tr('로그인이 필요합니다.'), code: '' }
  }
  const result = await api<null>('POST', '/api/auth/google/link/confirm', { linkTicket, password })
  return result.ok && result.status !== 204 ? invalidResponse<null>(result.status) : result
}

function invalidResponse<T>(status: number): ApiResult<T> {
  return { ok: false, status, data: null, message: tr('서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.'), code: '' }
}

// 시작·복귀는 사람의 요청이다. 자동 재확인은 유휴 세션이나 기기 쿠키를 연장하지 않는다.
// startup은 첫 화면, visible은 탭 복귀예요. 다른 탭의 통지(broadcast)와 충돌 확인(conflict)은 자동 요청으로 구별해요.
export function checkAccount(reason: 'startup' | 'visible' | 'broadcast' | 'conflict') {
  return api<User>('GET', '/api/auth/me', undefined, { background: reason === 'broadcast' || reason === 'conflict' })
}

// async 함수는 나중에 받을 결과를 Promise로 돌려줘요. path는 요청할 주소, body는 보낼 내용이에요.
// 물음표가 붙은 인자는 생략 가능해요. 예를 들어 GET으로 목록만 읽을 때는 보통 본문을 보내지 않아요.
export async function api<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
  options: ApiOptions = {},
): Promise<ApiResult<T>> {
  return send<T>(method, path, body, options, true)
}

// 요청 하나를 보낸다. mayRetry = 401 뒤에 로그인이 살아 있으면 한 번 다시 보내도 되는지 (다시 보낸 요청은 false)
async function send<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body: unknown,
  options: ApiOptions,
  mayRetry: boolean,
): Promise<ApiResult<T>> {
  // 보내는 순간 이 화면이 누구의 화면인지 적어 둔다
// 여기서 복사한 번호는 요청할 때의 회원이에요. 기다리는 사이 currentUserId가 달라지면 옛 응답의 반영을 막아요.
// headers는 본문 바깥의 추가 설명이에요. X-Planner-User는 화면의 회원 번호, Background는 자동 조회 여부예요.
  if (path === '/api/auth/logout') clearSettingsProof()
  const sentAs = currentUserId
  if (!isOnline()) {
    return sentAs === currentUserId ? offlineResult<T>(method) : staleResult()
  }
  if (options.background !== true) {
    lastUserRequestAt = Date.now()
  }
  const headers: Record<string, string> = {
    // 보내는 내용이 JSON 이라는 표시
    'Content-Type': 'application/json',
    // 우리 화면이 보낸 요청이라는 표시. 서버의 문지기는 이 헤더가 없는 POST 를 돌려보낸다
    'X-Requested-With': 'fetch',
  }
  const proof = settingsHeader(path, method)
  if (proof) headers['X-Settings-Proof'] = proof
  if (sentAs !== null) {
    headers['X-Planner-User'] = String(sentAs)
  }
  if (options.background === true) {
    headers['X-Planner-Background'] = '1'
  }

  let response: Response
  let text: string
  // 정한 시간이 지나도 답(내용까지)을 다 받지 못하면 요청을 멈춘다
  // fetch가 응답을 받거나 본문을 다 읽지 못한 채 오래 기다리면 타이머가 중단 신호를 보내요.
  // 여기서 대기를 멈춰도 이미 처리 중인 서버의 DB 저장이 취소된다는 보장은 없어요. finally는 성공과 실패 양쪽에서 실행돼요.
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), requestTimeoutMs)
  const request = beginNetworkRequest(Math.min(SLOW_REQUEST_MS, Math.max(1, requestTimeoutMs / 4)))
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    })
    text = await response.text()
    request.responded()
  } catch {
    // 요청이 서버에 닿지도 못했거나, 답을 받는 도중에 끊겼거나, 너무 늦어서 멈춘 경우
    if (sentAs !== currentUserId) {
      return staleResult()
    }
    if (!isOnline()) {
      return offlineResult<T>(method)
    }
    if (controller.signal.aborted) {
      request.failed()
      return { ok: false, status: 0, data: null, message: tr(TIMED_OUT_MESSAGE), code: TIMED_OUT }
    }
    request.failed()
    return { ok: false, status: 0, data: null, message: tr('서버에 연결할 수 없습니다.'), code: '' }
  } finally {
    clearTimeout(timer)
    request.end()
  }

  // 기다리는 사이 이 탭에서 로그아웃했거나 다른 계정으로 바뀌었다
  if (sentAs !== currentUserId) {
    return staleResult()
  }

  // 답의 내용을 읽는다. 내용이 없으면 null 로 둔다
  // 모든 답을 JSON으로 바꿀 수는 없어요. 내용이 비었다면 null을 유지해요. 내용이 있는데 읽지 못한 경우와 구별해요.
  // as T는 개발자가 예상한 타입을 알려 주는 표시예요. 서버가 정말 그 모양으로 보냈는지 자동 검사하지는 않아요.
  let data: unknown = null
  let readable = true
  if (text !== '') {
    try {
      data = JSON.parse(text)
    } catch {
      readable = false
    }
  }

  if (response.ok) {
    // 성공 번호(200 등)인데 내용이 JSON 이 아니면 우리 서버의 답이 아니다 (예: 주소 설정이 틀려서 화면 파일이 온 경우).
    // 성공으로 보면 "가입이 완료되었습니다" 같은 거짓 안내가 뜨므로 실패로 본다. 내용이 없는 답(204)은 성공이다
    if (!readable) {
      return invalidResponse<T>(response.status)
    }
    return { ok: true, status: response.status, data: data as T, message: '', code: '' }
  }

  // 상태 숫자가 같아도 이유가 다를 수 있어요. 409 중 ACCOUNT_CHANGED는 계정 재확인, SCHEDULE_CHANGED는 일정 재조회가 필요해요.
  // 어떤 이유인지 code로 구별하고 사람이 읽을 안내는 message로 따로 전달해요.
  const code = pickCode(data)
  const error = data as { requestId?: unknown; details?: unknown } | null
  const metadata = {
    ...(typeof error?.requestId === 'string' && { requestId: error.requestId }),
    ...(Array.isArray(error?.details) && { details: error.details.filter(item =>
      typeof item?.field === 'string' && typeof item?.message === 'string') }),
  }
  if (code === 'REAUTH_REQUIRED' && proof && proof === settingsHeader(path, method)) expireSettingsProof()

  // 다른 탭에서 계정이 바뀌었다. App 이 "지금 누구인지" 다시 물어보고 화면을 새로 그린다
  if (response.status === 409 && code === ACCOUNT_CHANGED && onAccountChanged !== null) {
    onAccountChanged()
  }

  const message = pickMessage(response.status, data)

  const differentEmail = path === '/api/auth/google/link' && code === 'GOOGLE_DIFFERENT_EMAIL'
  if (method === 'POST' && response.status === 409 && (path === '/api/auth/google/login' || differentEmail)
    && typeof data === 'object' && data !== null && 'email' in data && isGoogleEmail(data.email)) {
    if (code === 'GOOGLE_ACCOUNT_CHOICE' && 'choiceTicket' in data && typeof data.choiceTicket === 'string' && data.choiceTicket.trim()
      && 'alternateEmail' in data && isGoogleEmail(data.alternateEmail) && data.email.toLowerCase() !== data.alternateEmail.toLowerCase()) {
      const challenge = { choiceTicket: data.choiceTicket, email: data.email, alternateEmail: data.alternateEmail }
      return { ok: false, status: response.status, data: null, message, code, challenge, ...metadata }
    }
    if ((code === 'GOOGLE_LINK_REQUIRED' || (differentEmail && 'message' in data && typeof data.message === 'string' && data.message.trim()))
      && 'linkTicket' in data && typeof data.linkTicket === 'string' && data.linkTicket.trim()) {
      const challenge = { linkTicket: data.linkTicket, email: data.email }
      return { ok: false, status: response.status, data: null, message, code, challenge, ...metadata }
    }
    if (code === 'GOOGLE_SIGNUP_REQUIRED' && 'signupTicket' in data && typeof data.signupTicket === 'string' && data.signupTicket.trim()) {
      const challenge = { signupTicket: data.signupTicket, email: data.email }
      return { ok: false, status: response.status, data: null, message, code, challenge, ...metadata }
    }
  }

  // 로그인·가입·로그아웃·"나 누구야"를 뺀 요청에서 401 이 오면, 쓰는 도중에 로그인이 풀렸을 수 있다.
  // 바로 로그아웃시키지 않고 정말 풀렸는지 한 번 더 묻는다 (위의 checkLoginAgain)
  if (response.status === 401 && !isAuthPath(path) && sentAs !== null) {
    const check = await checkLoginAgain(options.background === true)
    if (sentAs !== currentUserId) {
      return staleResult()
    }
    // Google 계정 연결·해제는 세션만 확인하고 사용자가 직접 재시도한다.
    const googleMutation = method === 'POST' && (path === '/api/auth/google/link' || path === '/api/auth/google/link/confirm'
      || path === '/api/auth/google/pair' || path === '/api/auth/google/unpair'
      || (path === '/api/reauth' && typeof body === 'object' && body !== null && 'credential' in body))
    if (check === 'same' && mayRetry && !googleMutation) {
      return send<T>(method, path, body, options, false)
    }
    if (check === 'other') {
      onAccountChanged?.()
      return staleResult()
    }
    if (check === 'none' && onSessionExpired !== null) {
      onSessionExpired({ message, code })
    }
  }

  const serverText = typeof data === 'object' && data !== null && 'message' in data && typeof data.message === 'string' ? data.message : undefined
  return { ok: false, status: response.status, data: null, message, code, ...metadata, ...(serverText && { serverText }) }
}

function isGoogleEmail(value: unknown): value is string {
  return typeof value === 'string' && /^[^@\s]+@[^@\s]+$/.test(value)
}

// 실패했을 때 화면에 보여 줄 문장을 고른다
function pickMessage(status: number, data: unknown): string {
  // 502 는 화면 서버(또는 nginx)가 스프링 서버에 전달하지 못했다는 뜻이다
  if (status === 502) {
    return tr('서버에 연결할 수 없습니다.')
  }

  // 우리 서버가 보낸 안내는 {"message":"..."} 모양이다. 서버는 늘 한국어로 답해서, 고른 언어로 바꿔 쓴다.
  // timestamp 가 같이 들어 있으면 스프링이 자동으로 만든 오류라서 쓰지 않는다
  if (typeof data === 'object' && data !== null && 'message' in data && !('timestamp' in data)) {
    const message = data.message
    if (typeof message === 'string' && message !== '') {
      return trServer(message)
    }
  }

  return tr('요청을 처리하지 못했습니다.')
}

// 서버가 보낸 {"code":"..."} 를 꺼낸다. 없으면 빈 글자
function pickCode(data: unknown): string {
  if (typeof data === 'object' && data !== null && 'code' in data && typeof data.code === 'string') {
    return data.code
  }
  return ''
}
