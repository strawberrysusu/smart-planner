import { tr } from './i18n'
import { useState, type ComponentProps } from 'react'
import './AuthFields.css'

export type Field = 'email' | 'password' | 'passwordConfirm' | 'nickname' | 'code'

type Props = ComponentProps<'input'> & { name: Field; label: string; hint?: string; error?: string; iconToggle?: boolean }

export function AuthField({ name, label, hint, error, type = 'text', iconToggle, ...input }: Props) {
  const [visible, setVisible] = useState(false)
  const id = `auth-${name}`
  const action = visible ? tr('숨기기') : tr('보기')
  const description = [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(' ')
  return (
    <div className="auth-field">
      <label>
        <span>{label} <span aria-hidden="true" className="auth-required">*</span></span>
        <input {...input} name={name} id={id} required type={visible ? 'text' : type}
          className={type === 'password' ? 'auth-secret' : undefined}
          aria-invalid={error ? true : undefined} aria-describedby={description || undefined} />
      </label>
      {type === 'password' && (
        <button type="button" className="auth-toggle" aria-label={visible ? tr('{0} 숨기기', label) : tr('{0} 보기', label)} aria-controls={id}
          aria-pressed={visible} disabled={input.disabled} onClick={() => setVisible(!visible)}>
          {iconToggle ? <svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none"
            stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round">
            <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z" />
            <circle cx="12" cy="12" r="3" />
            {!visible && <path d="M3 3l18 18" />}
          </svg> : action}
        </button>
      )}
      {error && <p id={`${id}-error`} className="auth-error">{error}</p>}
      {hint && <p id={`${id}-hint`} className="auth-hint">{hint}</p>}
    </div>
  )
}
