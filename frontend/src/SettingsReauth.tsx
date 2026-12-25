import { useEffect, useId, useLayoutEffect, useRef, useState, type FormEvent } from 'react'
import { api } from './api'
import SettingsGoogleButton from './SettingsGoogleButton'
import { saveSettingsProof } from './settingsProof'
import { useSettingsPreferences } from './settingsPreferences'
import { reauthError, reauthText } from './SettingsReauthText'
import './SettingsReauth.css'

type Props = { onSuccess: () => void; onCancel: () => void; expired?: boolean; passwordOnly?: boolean }
type Methods = { emailAllowed: boolean; mailAvailable: boolean; googleClientId?: string }
type Proof = { token: string; ttlMs: number }

export default function SettingsReauth({ onSuccess, onCancel, expired = false, passwordOnly = false }: Props) {
  const { preferences } = useSettingsPreferences()
  const t = reauthText[preferences.language]
  const id = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const generation = useRef(0)
  const [googleKey, setGoogleKey] = useState<number | null>(0)
  const [attempt, setAttempt] = useState(0)
  const [methods, setMethods] = useState<Methods | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [email, setEmail] = useState(false)
  const [value, setValue] = useState('')
  const [busy, setBusy] = useState<'send' | 'verify' | null>(null)
  const [error, setError] = useState('')
  const [sentAt, setSentAt] = useState(0)
  const [wait, setWait] = useState(0)
  const googleClientId = passwordOnly ? undefined : methods?.googleClientId
  const emailAllowed = !passwordOnly && methods?.emailAllowed

  useLayoutEffect(() => {
    const el = dialog.current!
    el.showModal()
    return () => el.close()
  }, [])

  useLayoutEffect(() => {
    input.current?.focus()
  }, [email, busy])

  useEffect(() => {
    function hide() {
      generation.current++
      setGoogleKey(null)
      dialog.current?.close()
      setBusy(null)
      setValue('')
      if (input.current) input.current.value = ''
    }
    function show(event: PageTransitionEvent) {
      if (event.persisted && !dialog.current?.open) {
        dialog.current?.showModal()
        setGoogleKey(generation.current)
      }
    }
    window.addEventListener('pagehide', hide)
    window.addEventListener('pageshow', show)
    return () => {
      window.removeEventListener('pagehide', hide)
      window.removeEventListener('pageshow', show)
    }
  }, [])

  useEffect(() => {
    let active = true
    api<Methods>('GET', '/api/reauth').then(result => {
      if (!active) return
      if (result.ok && result.data) setMethods(result.data)
      else setLoadFailed(true)
    })
    return () => { active = false }
  }, [attempt])

  useEffect(() => {
    if (!sentAt) return
    const timer = window.setInterval(() => {
      const seconds = Math.max(0, Math.ceil((sentAt + 60_000 - Date.now()) / 1000))
      setWait(seconds)
      if (!seconds) window.clearInterval(timer)
    }, 1000)
    return () => window.clearInterval(timer)
  }, [sentAt])

  function cancel() {
    generation.current++
    dialog.current?.close()
    onCancel()
  }

  async function sendCode() {
    if (busy || wait || !methods?.emailAllowed || !methods.mailAvailable) return
    const current = generation.current
    setBusy('send')
    setError('')
    const result = await api<null>('POST', '/api/reauth/email', {})
    if (current !== generation.current || !dialog.current?.open) return
    setBusy(null)
    if (!result.ok) {
      setError(reauthError(t, result.code))
      return
    }
    setSentAt(Date.now())
    setWait(60)
    setValue('')
  }

  function verify(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    if (email ? !/^\d{6}$/.test(value) : !value) {
      setError(email ? t.invalid : t.missing)
      input.current?.focus()
      return
    }
    void submit(email ? { code: value } : { password: value })
  }

  async function submit(body: { password: string } | { code: string } | { credential: string; preparedNonce: string }) {
    if (busy || !dialog.current?.open) return
    const current = generation.current
    setBusy('verify')
    setError('')
    const result = await api<Proof>('POST', '/api/reauth', body)
    if (current !== generation.current || !dialog.current?.open) return
    const proof = result.data
    if (result.ok && typeof proof?.token === 'string' && proof.token && Number.isFinite(proof.ttlMs) && proof.ttlMs > 0) {
      saveSettingsProof(proof.token, proof.ttlMs)
      onSuccess()
      return
    }
    setBusy(null)
    setValue('')
    setError(reauthError(t, result.code))
  }

  return (
    <dialog
      ref={dialog}
      className="settings-reauth"
      aria-labelledby={`${id}-title`}
      aria-describedby={`${id}-hint`}
      aria-modal="true"
      onCancel={event => {
        event.preventDefault()
        cancel()
      }}
      onKeyDown={event => {
        event.stopPropagation()
        if (event.key === 'Tab') {
          const controls = event.currentTarget.querySelectorAll<HTMLElement>(
            'input, button:enabled, iframe:not([tabindex="-1"]), [role=button][tabindex="0"]',
          )
          const first = controls[0]
          const last = controls[controls.length - 1]
          if (event.target === (event.shiftKey ? first : last)) {
            event.preventDefault()
            const next = event.shiftKey ? last : first
            next.focus()
          }
        }
        if (event.key === 'Escape') {
          event.preventDefault()
          if (!event.nativeEvent.isComposing) cancel()
        }
      }}
    >
      <header>
        <h2 id={`${id}-title`}>{t.title}</h2>
        <p id={`${id}-hint`}>{expired ? t.expired : t.intro}</p>
      </header>
      {googleClientId && googleKey !== null && !email && !busy && (
        <SettingsGoogleButton key={googleKey} clientId={googleClientId} t={t}
          onVerify={(credential, preparedNonce) => void submit({ credential, preparedNonce })} />
      )}
      <form onSubmit={verify} noValidate>
        {!email && !googleClientId && emailAllowed && methods?.mailAvailable && <p>{t.socialHint}</p>}
        {(passwordOnly || methods?.emailAllowed === false) && <p>{t.passwordHint}</p>}
        {email && (
          <div>
            <p role="status">{sentAt ? t.sent : t.emailHint}</p>
            <button type="button" className="reauth-link" disabled={!!busy || wait > 0} onClick={sendCode}>
              {busy === 'send' ? t.sending : wait ? t.wait(wait) : sentAt ? t.resend : t.send}
            </button>
          </div>
        )}
        <label>
          {email ? t.code : googleClientId ? t.plannerPassword : t.password}
          <input
            key={email ? 'code' : 'password'}
            ref={input}
            type={email ? 'text' : 'password'}
            name={email ? 'code' : 'password'}
            inputMode={email ? 'numeric' : undefined}
            autoComplete={email ? 'one-time-code' : 'current-password'}
            maxLength={email ? 6 : undefined}
            value={value}
            readOnly={!!busy}
            aria-invalid={!!error && error !== t.REAUTH_GOOGLE}
            aria-describedby={error ? `${id}-error` : undefined}
            onChange={event => {
              setValue(event.target.value)
              setError('')
            }}
          />
        </label>
        {error && <p id={`${id}-error`} role="alert">{error}</p>}
        {loadFailed && (
          <div>
            <p role="alert">{t.failed}</p>
            <button type="button" className="reauth-link" disabled={!!busy} onClick={() => {
              setLoadFailed(false)
              setAttempt(n => n + 1)
            }}>{t.retry}</button>
          </div>
        )}
        {emailAllowed && (methods?.mailAvailable ? (
          <button type="button" className="reauth-link" disabled={!!busy} onClick={() => {
            setEmail(!email)
            setValue('')
            setError('')
          }}>{email ? t.passwordInstead : t.emailInstead}</button>
        ) : !googleClientId && <p role="status">{t.REAUTH_MAIL}</p>)}
        <div className="reauth-actions">
          <button type="button" className="btn-secondary" onClick={cancel}>{t.cancel}</button>
          <button type="submit" className="btn-primary" disabled={!!busy}>
            {busy === 'verify' ? t.verifying : t.verify}
          </button>
        </div>
      </form>
    </dialog>
  )
}
