import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { getCurrentUserId, googleNonce } from './api'
import { loadGoogleIdentity, renderGooglePopup } from './googleIdentity'
import type { reauthText } from './SettingsReauthText'

type Props = {
  clientId: string
  t: typeof reauthText.ko
  onVerify: (credential: string, preparedNonce: string) => void
}

export default function SettingsGoogleButton({ clientId, t, onVerify }: Props) {
  const host = useRef<HTMLDivElement>(null)
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<'loading' | 'ready' | 'googleUnavailable' | 'REAUTH_GOOGLE'>('loading')
  const verify = useEffectEvent(onVerify)

  useEffect(() => {
    const element = host.current!
    const owner = getCurrentUserId()
    let active = true
    let expiry: number | undefined
    let renderCheck: number | undefined
    const current = () => active && owner !== null && owner === getCurrentUserId() && element.isConnected
    function clear() {
      active = false
      window.clearTimeout(expiry)
      window.clearTimeout(renderCheck)
      element.replaceChildren()
    }
    function fail(error: 'googleUnavailable' | 'REAUTH_GOOGLE') {
      if (!current()) return
      clear()
      setState(error)
    }
    async function prepare() {
      try {
        const sdk = await loadGoogleIdentity()
        if (!current()) return
        const deadline = Date.now() + 5 * 60_000
        const result = await googleNonce('reauth')
        if (!current()) return
        const nonce = result.data?.nonce
        if (!result.ok || typeof nonce !== 'string' || !nonce.trim()) return fail('googleUnavailable')
        expiry = window.setTimeout(() => fail('REAUTH_GOOGLE'), Math.max(0, deadline - Date.now()))
        renderCheck = window.setTimeout(() => {
          if (!element.childElementCount) fail('googleUnavailable')
        }, 10_000)
        setState('ready')
        renderGooglePopup(sdk, element, clientId, nonce, credential => {
          if (!current()) return
          if (!credential || Date.now() >= deadline) return fail('REAUTH_GOOGLE')
          clear()
          verify(credential, nonce)
        })
      } catch {
        fail('googleUnavailable')
      }
    }
    void prepare()
    window.addEventListener('pagehide', clear)
    return () => {
      window.removeEventListener('pagehide', clear)
      clear()
    }
  }, [clientId, attempt])

  return (
    <div className="reauth-google">
      <p>{t.googleHint}</p>
      <div ref={host} />
      {state === 'loading' && <p role="status">{t.googleLoading}</p>}
      {state !== 'ready' && state !== 'loading' && <>
        <p role="alert">{t[state]}</p>
        <button type="button" className="reauth-link" onClick={() => {
          setState('loading')
          setAttempt(n => n + 1)
        }}>{t.googleRetry}</button>
      </>}
    </div>
  )
}
