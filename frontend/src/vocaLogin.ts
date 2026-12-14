import { api, getCurrentUserId, setCurrentUserId } from './api'
import { safeExternalUrl } from './links'

const pendingKey = 'pentask.voca.launch'
const stateKey = 'pentask.voca.state'
const start = '#voca-start'
const reply = '#voca-authorize='
const token = /^[A-Za-z0-9_-]{43}$/

export function vocaOrigin(raw: unknown) {
  const href = safeExternalUrl(raw)
  if (!href) return ''
  const url = new URL(href)
  if (url.username || url.password || url.pathname !== '/' || url.hash || url.search) return ''
  if (url.protocol !== 'https:' && !['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname)) return ''
  return url.origin
}

const origin = import.meta.env.VITE_VOCA_SSO === 'true' ? vocaOrigin(import.meta.env.VITE_VOCA_URL) : ''
export const vocaLink = origin ? '/' + start : safeExternalUrl(import.meta.env.VITE_VOCA_URL)

export function prepareVocaLogin() {
  if (!origin) return
  try {
    localStorage.setItem(pendingKey, JSON.stringify({ id: getCurrentUserId(), at: Date.now() }))
  } catch {
    // 저장소가 차단되면 새 탭에서 일반 단어장 링크를 안내한다.
  }
}

export function isVocaReturn() {
  return !!origin && (location.hash === start || location.hash.startsWith(reply))
}

function take(storage: Storage, key: string) {
  const raw = storage.getItem(key)
  storage.removeItem(key)
  if (!raw) throw new Error()
  const value = JSON.parse(raw)
  if (!Number.isSafeInteger(value.id) || value.id < 1 || !Number.isFinite(value.at) ||
      Math.abs(Date.now() - value.at) > 60000) throw new Error()
  return value
}

export async function continueVocaLogin() {
  const hash = location.hash
  history.replaceState(null, '', '/calendar')
  if (!origin) throw new Error()
  if (hash === start) {
    const launch = take(localStorage, pendingKey)
    const state = crypto.randomUUID()
    sessionStorage.setItem(stateKey, JSON.stringify({ ...launch, state }))
    location.replace(`${origin}/app/planner#start=${state}`)
    return
  }
  const saved = take(sessionStorage, stateKey)
  const [state, challenge, extra] = hash.slice(reply.length).split('.')
  if (!state || state !== saved.state || !token.test(challenge) || extra !== undefined) throw new Error()
  setCurrentUserId(saved.id)
  const result = await api<{ code: string }>('POST', '/api/auth/voca/authorize', { challenge })
  if (!result.ok || !result.data || !token.test(result.data.code)) throw new Error()
  location.replace(`${origin}/app/planner#finish=${state}.${result.data.code}`)
}
