// SDK의 작은 공개 인터페이스만 사용한다. Google One Tap을 시작하는 prompt()는 사용하지 않는다.
type GoogleIdentity = {
  initialize(config: {
    client_id: string; nonce: string; ux_mode: 'popup'; auto_select: false; button_auto_select: false
    callback: (response: { credential?: string }) => void
  }): void
  renderButton(container: HTMLElement, options: {
    type: 'standard'; theme: 'outline'; size: 'large'; text: 'continue_with'; locale: 'ko'
  }): void
}

function identity() {
  return (window as Window & { google?: { accounts?: { id?: GoogleIdentity } } }).google?.accounts?.id
}

let loading: Promise<GoogleIdentity> | null = null
const loadError = 'Google 버튼을 불러오지 못했어요. 네트워크나 브라우저 차단 설정을 확인한 뒤 다시 시도해 주세요.'

// 사용자 요청 전에 호출하지 않는다. 실패한 스크립트는 제거해서 다시 불러올 수 있다.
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
        reject(new Error(loadError))
      }
    }
    const timer = setTimeout(() => finish(), 12_000)
    script.src = 'https://accounts.google.com/gsi/client'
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
  sdk.renderButton(container, { type: 'standard', theme: 'outline', size: 'large', text: 'continue_with', locale: 'ko' })
}
