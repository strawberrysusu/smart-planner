import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { tr } from './i18n'
import { useAuthErrors } from './useAuthErrors'

export function useEmailCode(step: 'checking' | 'retry' | 'unavailable' | 'email' | 'form' | 'code', initialEmail = '') {
  const [email, setEmail] = useState(initialEmail.trim())
  const [code, setCode] = useState('')
  const [notice, setNotice] = useState('')
  const [sentEmail, setSentEmail] = useState('')
  const [sentAt, setSentAt] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [limitUntil, setLimitUntil] = useState(0)
  const [attempts, setAttempts] = useState(0)
  const [busy, setBusy] = useState<'request' | 'verify' | null>(null)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const locked = useRef(false)

  const trimmedEmail = email.trim()
  const sameEmail = sentEmail !== '' && trimmedEmail.toLowerCase() === sentEmail
  const deadline = Math.max(limitUntil, sameEmail ? sentAt + 60_000 : 0)
  const wait = Math.max(0, Math.ceil((deadline - now) / 1000))
  const expiresAt = sentAt + 600_000
  const expired = sentAt > 0 && now >= expiresAt
  const exhausted = attempts >= 5
  const validRequest = sameEmail && sentAt > 0 && !expired && !exhausted
  const ticking = wait > 0 || ((step === 'email' || step === 'code') && validRequest)

  useEffect(() => {
    if (!ticking) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [ticking])

  useLayoutEffect(() => {
    if (step === 'email') form.current?.querySelector<HTMLInputElement>('input[name="email"]')?.focus()
    else if (step === 'code') form.current?.querySelector<HTMLInputElement>('input[name="code"]')?.focus()
  }, [step, sentAt, form])

  const requestText = busy === 'request'
    ? tr('요청 중…')
    : wait > 0
      ? tr('{0}초 후 다시 요청', wait)
      : step === 'code' ? tr('인증번호 다시 받기') : tr('인증번호 받기')

  function changeEmail(value: string) {
    setEmail(value)
    clear('email')
    setNow(Date.now())
  }

  function begin(action: 'request' | 'verify') {
    locked.current = true
    setBusy(action)
  }

  function finish(requestStatus?: number) {
    locked.current = false
    setBusy(null)
    const time = Date.now()
    setNow(time)
    if (requestStatus === 429) setLimitUntil(time + 60_000)
    return time
  }

  function sent(address: string, time: number, text: string) {
    setNotice(text)
    setAttempts(0)
    setSentAt(time)
    setSentEmail(address.trim().toLowerCase())
    setLimitUntil(0)
    setCode('')
  }

  function canVerify() {
    if (locked.current || !validRequest) return false
    if (Date.now() >= expiresAt) {
      setNow(Date.now())
      return false
    }
    if (!/^\d{6}$/.test(code)) {
      report({ code: tr('인증번호는 숫자 6자리로 입력해 주세요.') })
      return false
    }
    return true
  }

  function rejectCode(text: string) {
    setAttempts(count => count + 1)
    report({ code: text })
  }

  return {
    form, errors, report, clear, message, setMessage, email, trimmedEmail, changeEmail, sentEmail,
    code, setCode, notice, setNotice, setNow, wait, expired, exhausted, validRequest,
    busy, locked, requestText, begin, finish, sent, canVerify, rejectCode,
  }
}
