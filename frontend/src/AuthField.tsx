import { tr } from './i18n'
import { useState, type ComponentProps } from 'react'
import './AuthFields.css'

export type Field = 'email' | 'password' | 'passwordConfirm' | 'nickname' | 'code'

type Props = ComponentProps<'input'> & { name: Field; label: string; hint?: string; error?: string }

export function AuthField({ name, label, hint, error, type = 'text', ...input }: Props) {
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
          aria-pressed={visible} disabled={input.disabled} onClick={() => setVisible(!visible)}>{action}</button>
      )}
      {error && <p id={`${id}-error`} className="auth-error">{error}</p>}
      {hint && <p id={`${id}-hint`} className="auth-hint">{hint}</p>}
    </div>
  )
}
