import { tr } from './i18n.ts'
import { useEffect, useRef, useState } from 'react'
import type { Field } from './AuthField'

type AuthErrors = Partial<Record<Field, string>>

export function emailError(value: string) {
  const email = value.trim()
  if (!email) return tr('이메일을 입력해 주세요.')
  if (email.length > 100) return tr('이메일은 100자 이하여야 합니다.')
  const [local, domain, ...extra] = email.split('@')
  if (!domain || extra.length || local.length > 64 || !/^[A-Za-z0-9_%+-]+(?:\.[A-Za-z0-9_%+-]+)*$/.test(local)
    || !/^(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}$/.test(domain)) {
    return tr('이메일 형식이 올바르지 않습니다.')
  }
}

export function useAuthErrors() {
  const form = useRef<HTMLFormElement>(null)
  const [errors, setErrors] = useState<AuthErrors>({})
  const [message, setMessage] = useState('')
  const focusPending = useRef(false)

  useEffect(() => {
    if (focusPending.current) {
      form.current?.querySelector<HTMLInputElement>('input[aria-invalid="true"]')?.focus()
      focusPending.current = false
    }
  }, [errors])

  function report(next: AuthErrors = {}) {
    setMessage('')
    setErrors(next)
    focusPending.current = Object.values(next).some(Boolean)
    return focusPending.current
  }

  function clear(field: Field) {
    setMessage('')
    setErrors(previous => {
      const next = { ...previous }
      delete next[field]
      if (field === 'password') delete next.passwordConfirm
      return next
    })
  }

  return { form, errors, report, clear, message, setMessage }
}
