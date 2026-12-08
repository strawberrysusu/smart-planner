// 서버와 주고받는 일을 한 곳에 모은 파일. 화면의 모든 서버 요청은 api() 를 거친다

// 서버가 돌려주는 회원 정보.
// situation 과 useType 이 null 이면 아직 설문을 하지 않은 회원이다
export type User = {
  id: number
  email: string
  nickname: string
  situation: string | null
  useType: string | null
}

// api() 가 돌려주는 결과
export type ApiResult<T> = {
  ok: boolean // 성공했는지
  status: number // 상태 코드 (200, 401 ...). 서버에 닿지 못했으면 0
  data: T | null // 성공했을 때 서버가 준 값
  message: string // 실패했을 때 화면에 보여 줄 문장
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
export function setCurrentUserId(id: number | null) {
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
// 창을 띄워 두기만 하고 30분 동안 아무것도 하지 않으면 로그인이 풀린다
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
const TIMED_OUT_MESSAGE = '응답이 너무 늦어서 기다리기를 멈췄어요. 저장하던 중이었다면 새로고침해서 저장됐는지 확인한 뒤 다시 해 주세요.'

// 요청을 보낸 뒤 이 탭에서 로그아웃하거나 다른 계정으로 바뀌었으면, 늦게 온 답은 예전 계정의 것이라 쓰지 않는다
function staleResult<T>(): ApiResult<T> {
  return {
    ok: false,
    status: 409,
    data: null,
    message: '계정이 바뀌어서 예전 화면의 요청 결과는 쓰지 않았습니다.',
    code: ACCOUNT_CHANGED,
  }
}

export async function api<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
  options: ApiOptions = {},
): Promise<ApiResult<T>> {
  // 보내는 순간 이 화면이 누구의 화면인지 적어 둔다
  const sentAs = currentUserId
  const headers: Record<string, string> = {
    // 보내는 내용이 JSON 이라는 표시
    'Content-Type': 'application/json',
    // 우리 화면이 보낸 요청이라는 표시. 서버의 문지기는 이 헤더가 없는 POST 를 돌려보낸다
    'X-Requested-With': 'fetch',
  }
  if (sentAs !== null) {
    headers['X-Planner-User'] = String(sentAs)
  }
  if (options.background === true) {
    headers['X-Planner-Background'] = '1'
  }

  let response: Response
  let text: string
  // 정한 시간이 지나도 답(내용까지)을 다 받지 못하면 요청을 멈춘다
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), requestTimeoutMs)
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    })
    text = await response.text()
  } catch {
    // 요청이 서버에 닿지도 못했거나, 답을 받는 도중에 끊겼거나, 너무 늦어서 멈춘 경우
    if (sentAs !== currentUserId) {
      return staleResult()
    }
    if (controller.signal.aborted) {
      return { ok: false, status: 0, data: null, message: TIMED_OUT_MESSAGE, code: TIMED_OUT }
    }
    return { ok: false, status: 0, data: null, message: '서버에 연결할 수 없습니다.', code: '' }
  } finally {
    clearTimeout(timer)
  }

  // 기다리는 사이 이 탭에서 로그아웃했거나 다른 계정으로 바뀌었다
  if (sentAs !== currentUserId) {
    return staleResult()
  }

  // 답의 내용을 읽는다. 내용이 없으면 null 로 둔다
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
      return {
        ok: false,
        status: response.status,
        data: null,
        message: '서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.',
        code: '',
      }
    }
    return { ok: true, status: response.status, data: data as T, message: '', code: '' }
  }

  const code = pickCode(data)

  // 다른 탭에서 계정이 바뀌었다. App 이 "지금 누구인지" 다시 물어보고 화면을 새로 그린다
  if (response.status === 409 && code === ACCOUNT_CHANGED && onAccountChanged !== null) {
    onAccountChanged()
  }

  const message = pickMessage(response.status, data)

  // 로그인과 "나 누구야" 확인을 뺀 요청에서 401 이 오면, 쓰는 도중에 로그인이 풀린 것이다
  const isAuthCheck = path === '/api/auth/login' || path === '/api/auth/me'
  if (response.status === 401 && !isAuthCheck && onSessionExpired !== null) {
    onSessionExpired({ message, code })
  }

  return { ok: false, status: response.status, data: null, message, code }
}

// 실패했을 때 화면에 보여 줄 문장을 고른다
function pickMessage(status: number, data: unknown): string {
  // 502 는 화면 서버(또는 nginx)가 스프링 서버에 전달하지 못했다는 뜻이다
  if (status === 502) {
    return '서버에 연결할 수 없습니다.'
  }

  // 우리 서버가 보낸 안내는 {"message":"..."} 모양이다. 그 문장을 그대로 쓴다.
  // timestamp 가 같이 들어 있으면 스프링이 자동으로 만든 오류라서 쓰지 않는다
  if (typeof data === 'object' && data !== null && 'message' in data && !('timestamp' in data)) {
    const message = data.message
    if (typeof message === 'string' && message !== '') {
      return message
    }
  }

  return '요청을 처리하지 못했습니다.'
}

// 서버가 보낸 {"code":"..."} 를 꺼낸다. 없으면 빈 글자
function pickCode(data: unknown): string {
  if (typeof data === 'object' && data !== null && 'code' in data && typeof data.code === 'string') {
    return data.code
  }
  return ''
}
