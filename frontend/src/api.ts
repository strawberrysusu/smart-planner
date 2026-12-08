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
}

// 로그인이 풀렸을 때 부를 함수. App 이 등록해 둔다
let onSessionExpired: (() => void) | null = null

export function setSessionExpiredHandler(handler: (() => void) | null) {
  onSessionExpired = handler
}

export async function api<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
): Promise<ApiResult<T>> {
  let response: Response
  try {
    response = await fetch(path, {
      method,
      headers: {
        // 보내는 내용이 JSON 이라는 표시
        'Content-Type': 'application/json',
        // 우리 화면이 보낸 요청이라는 표시. 서버의 문지기는 이 헤더가 없는 POST 를 돌려보낸다
        'X-Requested-With': 'fetch',
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    // 요청이 서버에 닿지도 못한 경우
    return { ok: false, status: 0, data: null, message: '서버에 연결할 수 없습니다.' }
  }

  // 답의 내용을 읽는다. 내용이 없거나 JSON 이 아니면 null 로 둔다
  let data: unknown = null
  try {
    const text = await response.text()
    if (text !== '') {
      data = JSON.parse(text)
    }
  } catch {
    data = null
  }

  if (response.ok) {
    return { ok: true, status: response.status, data: data as T, message: '' }
  }

  // 로그인과 "나 누구야" 확인을 뺀 요청에서 401 이 오면, 쓰는 도중에 로그인이 풀린 것이다
  const isAuthCheck = path === '/api/auth/login' || path === '/api/auth/me'
  if (response.status === 401 && !isAuthCheck && onSessionExpired !== null) {
    onSessionExpired()
  }

  return { ok: false, status: response.status, data: null, message: pickMessage(response.status, data) }
}

// 실패했을 때 화면에 보여 줄 문장을 고른다
function pickMessage(status: number, data: unknown): string {
  // 502 는 화면 서버가 스프링 서버에 전달하지 못했다는 뜻이다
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
