import { tr } from './i18n'
import { selectedLanguage } from './settingsPreferences.ts'

type GoogleIdentity = {
  initialize(config: {
    client_id: string; nonce: string; ux_mode: 'popup'; auto_select: false; button_auto_select: false
    callback: (response: { credential?: string }) => void
  }): void
  renderButton(container: HTMLElement, options: {
    type: 'standard'; theme: 'outline'; size: 'medium' | 'large'; text: 'signin' | 'continue_with'; locale: 'ko' | 'en' | 'ja'
    width?: string
    logo_alignment?: 'center'
  }): void
}

function buttonLocale() {
  const language = selectedLanguage()
  if (language) return language
  const browser = window.navigator.language.toLowerCase().split('-')[0]
  return browser === 'en' || browser === 'ja' ? browser : 'ko'
}

function identity() {
  const sdk = (window as Window & { google?: { accounts?: { id?: GoogleIdentity } } }).google?.accounts?.id
  return typeof sdk?.initialize === 'function' && typeof sdk.renderButton === 'function' ? sdk : undefined
}

let loading: Promise<GoogleIdentity> | null = null
const loadError = 'Google 버튼을 불러오지 못했어요. 네트워크나 브라우저 차단 설정을 확인한 뒤 다시 시도해 주세요.'

export function loadGoogleIdentity(): Promise<GoogleIdentity> {
  const ready = identity()
  if (ready) return Promise.resolve(ready)
  if (loading) return loading
  loading = new Promise<GoogleIdentity>((resolve, reject) => {
    const script = document.createElement('script')
    const finish = (sdk?: GoogleIdentity) => {
      clearTimeout(timer)
      script.onload = script.onerror = null
      if (sdk) resolve(sdk)
      else {
        script.remove()
        reject(new Error(tr(loadError)))
      }
    }
    const timer = setTimeout(() => finish(), 12_000)
    // GIS가 iframe 준비 전 그리는 기본 버튼의 스타일에도 문서의 CSP nonce를 전달한다.
    const styleNonce = document.querySelector<HTMLScriptElement>('script[type="module"][nonce]')?.nonce
    if (styleNonce) script.nonce = styleNonce
    script.src = `https://accounts.google.com/gsi/client?hl=${buttonLocale()}`
    script.async = true
    script.onload = () => finish(identity())
    script.onerror = () => finish()
    document.head.appendChild(script)
  }).finally(() => { loading = null })
  return loading
}

export function renderGooglePopup(sdk: GoogleIdentity, container: HTMLElement, clientId: string, nonce: string,
  onCredential: (credential: string) => void) {
  let used = false
  sdk.initialize({ client_id: clientId, ux_mode: 'popup', nonce, auto_select: false, button_auto_select: false,
    callback: (response) => {
      if (used) return
      used = true
      onCredential(response?.credential ?? '')
    },
  })
  const login = container.closest('.login-providers')
  // medium은 개인 계정이 표시되지 않는다. 공식 버튼 전체를 32px에서 50px로 비례 확대한다.
  const scale = 50 / 32
  if (login) container.style.setProperty('--google-login-scale', String(scale))
  let lastWidth = -1
  let lastLocale: string | undefined
  function fit() {
    const width = login ? Math.min(400, Math.round(login.clientWidth / scale)) : 0
    const locale = buttonLocale()
    if (used || (width === lastWidth && locale === lastLocale)) return
    if (lastWidth !== -1) container.replaceChildren()
    lastWidth = width
    lastLocale = locale
    sdk.renderButton(container, {
      type: 'standard', theme: 'outline', size: login ? 'medium' : 'large', locale,
      text: login ? 'signin' : 'continue_with',
      ...(login && { logo_alignment: 'center' as const }),
      ...(width && { width: String(width) }),
    })
  }
  fit()
  return fit
}
