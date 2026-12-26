import { clearSettingsProof, expireSettingsProof, settingsHeader } from './settingsProof.ts'
import { tr, trServer } from './i18n.ts'
import { beginNetworkRequest, isOnline, SLOW_REQUEST_MS } from './networkStatus.ts'
import { recoveryDeadline } from './recoveryDeadline.ts'
import { takeSocialCallback, type SocialProvider, type SocialReturn } from './socialCallback.ts'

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
export type RecoveryChallenge = { recoveryTicket: string; scheduledFor: string }
export type SocialEnrollment = { provider: SocialProvider; ticket: string }
export type SocialConfig = Record<SocialProvider, boolean> & { naverReviewOnly: boolean }

export type ApiResult<T> = {
  ok: boolean
  status: number
  data: T | null
  sessionEnded?: boolean
  challenge?: GoogleLinkChallenge | GoogleSignupChallenge | GoogleChoiceChallenge
  recovery?: RecoveryChallenge
  enrollment?: SocialEnrollment
  message: string
  requestId?: string
  details?: { field: string; message: string }[]
  serverText?: string
  code: string
}

export const ACCOUNT_CHANGED = 'ACCOUNT_CHANGED'
export type LogoutScope = 'all' | 'delete' | 'password' | `unlink-${SocialProvider}`
export type Logout = (scope?: LogoutScope) => void | Promise<void>

export const SCHEDULE_CHANGED = 'SCHEDULE_CHANGED'

export function isStale(result: { status: number; code: string }, staleStatuses: number[]) {
  return staleStatuses.includes(result.status) && result.code !== ACCOUNT_CHANGED
}

let currentUserId: number | null = null

export function setCurrentUserId(id: number | null) {
  if (id === null || id !== currentUserId) clearSettingsProof()
  if (id !== null) takeSocialCallback()
  currentUserId = id
}

export function getCurrentUserId() {
  return currentUserId
}

export const SESSION_ENDED = 'SESSION_ENDED'

let onSessionExpired: ((result: { message: string; code: string }) => void) | null = null

export function setSessionExpiredHandler(handler: ((result: { message: string; code: string }) => void) | null) {
  onSessionExpired = handler
}

export type ApiOptions = {
  background?: boolean
}

let onAccountChanged: (() => void) | null = null

export function setAccountChangedHandler(handler: (() => void) | null) {
  onAccountChanged = handler
}

let requestTimeoutMs = 20_000

export function setRequestTimeoutMs(ms: number) {
  requestTimeoutMs = ms
}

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

function staleResult<T>(): ApiResult<T> {
  return {
    ok: false,
    status: 409,
    data: null,
    message: tr('계정이 바뀌어서 예전 화면의 요청 결과는 쓰지 않았습니다.'),
    code: ACCOUNT_CHANGED,
  }
}

let lastUserRequestAt = 0

const KEEP_ALIVE_MAX_MS = 5 * 60_000
let keepAliveEveryMs = KEEP_ALIVE_MAX_MS
let keepAliveKnown = false
let keepAliveTriedAt = 0
let keepAliveSending = false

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

export function resetKeepAliveForTest() {
  lastUserRequestAt = 0
  keepAliveEveryMs = KEEP_ALIVE_MAX_MS
  keepAliveKnown = false
  keepAliveTriedAt = 0
  keepAliveSending = false
}

type LoginCheck = 'same' | 'other' | 'none' | 'unknown'
let checkingLogin: Promise<LoginCheck> | null = null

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

function isAuthPath(path: string) {
  return path === '/api/auth/login' || path === '/api/auth/me' || path === '/api/auth/logout' || path === '/api/auth/signup'
    || path === '/api/auth/signup/verify' || path === '/api/auth/recover'
    || path === '/api/auth/google/login' || path === '/api/auth/google/confirm' || path === '/api/auth/google/signup'
    || path === '/api/auth/google/choose' || path === '/api/auth/google/connect'
    || path === '/api/auth/email-login/config' || path === '/api/auth/email-login/request'
    || path === '/api/auth/email-login/verify'
    || path.startsWith('/api/auth/social/')
}

export function login(email: string, password: string, rememberMe: boolean) {
  return api<User>('POST', '/api/auth/login', { email, password, rememberMe })
}

export function recoverAccount(recoveryTicket: string) {
  return api<User>('POST', '/api/auth/recover', { recoveryTicket })
}

export function socialConfig() {
  return api<SocialConfig>('GET', '/api/auth/social/config', undefined, { background: true })
}

export function startSocialLogin(provider: SocialProvider, rememberMe: boolean) {
  return api<{ url: string }>('POST', '/api/auth/social/start', { provider, rememberMe })
}

export function exchangeSocialCode(callback: SocialReturn) {
  return api<User>('POST', '/api/auth/social/callback', callback)
}

export function sendSocialCode(ticket: string, email: string) {
  return api<{ message: string }>('POST', '/api/auth/social/send', { ticket, email })
}

export function confirmSocialEmail(ticket: string, email: string, code: string) {
  return api<User>('POST', '/api/auth/social/confirm', { ticket, email, code })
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

export function checkAccount(reason: 'startup' | 'visible' | 'broadcast' | 'conflict') {
  return api<User>('GET', '/api/auth/me', undefined, { background: reason === 'broadcast' || reason === 'conflict' })
}

export async function api<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
  options: ApiOptions = {},
): Promise<ApiResult<T>> {
  return send<T>(method, path, body, options, true)
}

async function send<T>(
  method: 'GET' | 'POST' | 'PUT' | 'DELETE',
  path: string,
  body: unknown,
  options: ApiOptions,
  mayRetry: boolean,
): Promise<ApiResult<T>> {
  if (path === '/api/auth/logout') clearSettingsProof()
  const sentAs = currentUserId
  if (!isOnline()) {
    return sentAs === currentUserId ? offlineResult<T>(method) : staleResult()
  }
  if (options.background !== true) {
    lastUserRequestAt = Date.now()
  }
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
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

  if (sentAs !== currentUserId) {
    return staleResult()
  }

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
    if (!readable) {
      return invalidResponse<T>(response.status)
    }
    const result: ApiResult<T> = { ok: true, status: response.status, data: data as T, message: '', code: '' }
    if (path === '/api/settings/password') result.sessionEnded = response.headers.get('X-Planner-Session-Ended') === 'true'
    return result
  }

  const code = pickCode(data)
  const error = data as { requestId?: unknown; details?: unknown } | null
  const metadata = {
    ...(typeof error?.requestId === 'string' && { requestId: error.requestId }),
    ...(Array.isArray(error?.details) && { details: error.details.filter(item =>
      typeof item?.field === 'string' && typeof item?.message === 'string') }),
  }
  if (code === 'REAUTH_REQUIRED' && proof && proof === settingsHeader(path, method)) expireSettingsProof()

  if (response.status === 409 && code === ACCOUNT_CHANGED && onAccountChanged !== null) {
    onAccountChanged()
  }

  const message = pickMessage(response.status, data)
  const serverText = typeof data === 'object' && data !== null && 'message' in data && typeof data.message === 'string' ? data.message : undefined

  if (method === 'POST' && sentAs === null && response.status === 409 && code === 'ACCOUNT_RECOVERY_REQUIRED'
    && (path === '/api/auth/login' || path === '/api/auth/google/login' || path === '/api/auth/email-login/verify'
      || path === '/api/auth/social/callback')
    && typeof data === 'object' && data !== null && 'recoveryTicket' in data && typeof data.recoveryTicket === 'string'
    && data.recoveryTicket.trim() && 'scheduledFor' in data && typeof data.scheduledFor === 'string'
    && recoveryDeadline(data.scheduledFor)) {
    const recovery = { recoveryTicket: data.recoveryTicket, scheduledFor: data.scheduledFor }
    return { ok: false, status: response.status, data: null, message, code, recovery, ...metadata }
  }

  if (method === 'POST' && sentAs === null && path === '/api/auth/social/callback'
    && response.status === 409 && code === 'SOCIAL_ENROLL'
    && typeof data === 'object' && data !== null && 'provider' in data
    && (data.provider === 'naver' || data.provider === 'kakao')
    && 'ticket' in data && typeof data.ticket === 'string' && data.ticket.trim()) {
    const enrollment: SocialEnrollment = { provider: data.provider, ticket: data.ticket }
    return { ok: false, status: response.status, data: null, message, code, enrollment, ...metadata }
  }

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

  if (response.status === 401 && !isAuthPath(path) && sentAs !== null) {
    const check = await checkLoginAgain(options.background === true)
    if (sentAs !== currentUserId) {
      return staleResult()
    }
    const googleMutation = method === 'POST' && (path === '/api/auth/google/link' || path === '/api/auth/google/link/confirm'
      || path === '/api/auth/google/pair' || path === '/api/auth/google/unpair'
      || (path === '/api/reauth' && typeof body === 'object' && body !== null && 'credential' in body))
    const endingSessions = method === 'DELETE' && (path === '/api/account' || path.startsWith('/api/settings/social/'))
    if (check === 'same' && mayRetry && !googleMutation && !endingSessions) {
      return send<T>(method, path, body, options, false)
    }
    if (check === 'other') {
      onAccountChanged?.()
      return staleResult()
    }
    if (check === 'none' && onSessionExpired !== null) {
      onSessionExpired({ message: serverText || message, code })
    }
  }

  return { ok: false, status: response.status, data: null, message, code, ...metadata, ...(serverText && { serverText }) }
}

function isGoogleEmail(value: unknown): value is string {
  return typeof value === 'string' && /^[^@\s]+@[^@\s]+$/.test(value)
}

function pickMessage(status: number, data: unknown): string {
  if (status === 502) {
    return tr('서버에 연결할 수 없습니다.')
  }

  if (typeof data === 'object' && data !== null && 'message' in data && !('timestamp' in data)) {
    const message = data.message
    if (typeof message === 'string' && message !== '') {
      return trServer(message)
    }
  }

  return tr('요청을 처리하지 못했습니다.')
}

function pickCode(data: unknown): string {
  if (typeof data === 'object' && data !== null && 'code' in data && typeof data.code === 'string') {
    return data.code
  }
  return ''
}
