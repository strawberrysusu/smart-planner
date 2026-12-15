// 이 파일 한눈에 보기: googleIdentity.ts
//
// 로그인 화면은 설정이 활성화되면, 계정 연결은 사용자가 요청하면 버튼을 준비해요.
// 외부 자바스크립트를 읽어 오는 일과, 다 읽은 도구로 선택 버튼을 그리는 일을 두 함수로 분리해요.
// type은 우리가 사용할 기능의 모양을 기록해요. 그 자체로는 네트워크 요청도, 인증도 일어나지 않아요.
// 예를 들어 callback은 버튼에서 결과가 왔을 때 실행할 함수이고 credential?의 ?는 값이 없을 수도 있다는 뜻이에요.

import { tr } from './i18n'
import { selectedLanguage } from './settingsPreferences.ts'

// SDK의 작은 공개 인터페이스만 사용한다. Google One Tap을 시작하는 prompt()는 사용하지 않는다.
type GoogleIdentity = {
  initialize(config: {
    client_id: string; nonce: string; ux_mode: 'popup'; auto_select: false; button_auto_select: false
    callback: (response: { credential?: string }) => void
  }): void
  renderButton(container: HTMLElement, options: {
    type: 'standard'; theme: 'outline'; size: 'large'; text: 'continue_with'; locale: 'ko' | 'en' | 'ja'
  }): void
}

function buttonLocale() {
  const language = selectedLanguage()
  if (language) return language
  const browser = window.navigator.language.toLowerCase().split('-')[0]
  return browser === 'en' || browser === 'ja' ? browser : 'ko'
}

// window는 브라우저 창이 제공하는 공용 객체예요. ?.는 왼쪽 값이 없을 때 즉시 undefined를 줘요.
// 아직 도구가 설치되지 않았다면 google.accounts.id를 끝까지 따라가다 오류를 내지 않도록 해요.
function identity() {
  const sdk = (window as Window & { google?: { accounts?: { id?: GoogleIdentity } } }).google?.accounts?.id
  return typeof sdk?.initialize === 'function' && typeof sdk.renderButton === 'function' ? sdk : undefined
}

// Promise는 나중에 완료될 일의 결과를 받을 수 있는 객체예요. 이미 다운로드 중이면 같은 일을 기다려요.
// 여러 번 눌러도 같은 스크립트가 동시에 여러 개 붙지 않게 해요.
let loading: Promise<GoogleIdentity> | null = null
const loadError = 'Google 버튼을 불러오지 못했어요. 네트워크나 브라우저 차단 설정을 확인한 뒤 다시 시도해 주세요.'

// 실패한 스크립트는 제거해서 다시 불러올 수 있다.
export function loadGoogleIdentity(): Promise<GoogleIdentity> {
  const ready = identity()
  if (ready) return Promise.resolve(ready)
  if (loading) return loading
  loading = new Promise<GoogleIdentity>((resolve, reject) => {
    const script = document.createElement('script')
    // 정상 로드, 네트워크 오류, 12초 경과 중 먼저 끝난 경로가 정리도 맡아요. resolve는 성공값을 주고
    // reject는 실패를 알리며 호출한 쪽의 catch로 이어져요. finally가 loading을 비워 다음 시도를 허용해요.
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
  // 팝업 콜백이 같은 시도에서 두 번 불려도 첫 결과만 전달해요. 실제 로그인 여부는 이후 서버 답을 보고 결정해요.
  // 이 화면 변수만으로 신원을 확인할 수 없어요. 서버의 GoogleCredentialVerifier가 따로 검증해요.
  let used = false
  sdk.initialize({ client_id: clientId, ux_mode: 'popup', nonce, auto_select: false, button_auto_select: false,
    callback: (response) => {
      if (used) return
      used = true
      onCredential(response?.credential ?? '')
    },
  })
  sdk.renderButton(container, { type: 'standard', theme: 'outline', size: 'large', text: 'continue_with', locale: buttonLocale() })
}
