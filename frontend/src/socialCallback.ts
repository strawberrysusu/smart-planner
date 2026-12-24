export type SocialProvider = 'naver' | 'kakao'
export type SocialReturn = { provider: SocialProvider; code: string; state: string }

let pending: SocialReturn | 'cancelled' | null = null
let reviewMode = false

type CallbackWindow = {
  location: { pathname: string; search: string; origin: string }
  history: { replaceState: (state: null, title: string, url: string) => void }
}

const browser = () => (globalThis as { window?: CallbackWindow }).window

export function isNaverReview() {
  return reviewMode
}

// 진단 수집과 다른 화면 초기화보다 먼저 인증값을 주소와 방문 기록에서 제거한다.
export function captureSocialCallback(): void {
  const win = browser()
  if (!win) return
  const { pathname, search } = win.location
  const params = new URLSearchParams(search)
  reviewMode = (pathname === '/' || pathname === '/calendar') && params.get('naver-review') === '1'
  if (pathname !== '/oauth/naver' && pathname !== '/oauth/kakao') return
  const provider = pathname === '/oauth/naver' ? 'naver' : 'kakao'
  win.history.replaceState(null, '', '/calendar')
  const codes = params.getAll('code')
  const states = params.getAll('state')
  pending = !params.has('error') && codes.length === 1 && states.length === 1
    && codes[0].trim() && states[0].trim() && codes[0].length <= 4096 && states[0].length <= 512
    ? { provider, code: codes[0], state: states[0] }
    : 'cancelled'
}

export function hasSocialCallback() {
  return pending !== null
}

export function takeSocialCallback() {
  const value = pending
  pending = null
  return value
}

export function authorizationUrl(provider: SocialProvider, value: unknown): string | null {
  const win = browser()
  if (!win || typeof value !== 'string') return null
  let url: URL
  try { url = new URL(value) } catch { return null }
  const endpoint = provider === 'naver'
    ? 'https://nid.naver.com/oauth2/authorize'
    : 'https://kauth.kakao.com/oauth/authorize'
  const query = url.searchParams
  if (url.origin + url.pathname !== endpoint || url.username || url.password || url.hash
    || query.get('response_type') !== 'code' || !query.get('state')
    || query.getAll('redirect_uri').length !== 1
    || query.get('redirect_uri') !== win.location.origin + '/oauth/' + provider) return null
  return url.href
}
