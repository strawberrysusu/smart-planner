import { tr } from './i18n'
import { useEffect, useState } from 'react'
import { mailOutbox } from './api'
import './LocalMailOutbox.css'

type Props = {
  kind: 'signup' | 'email-login'
  email: string
  onUseCode: (code: string) => void
}

export default function LocalMailOutbox({ kind, email, onUseCode }: Props) {
  const [code, setCode] = useState('')

  useEffect(() => {
    let active = true
    let timer: number | undefined
    let tries = 0
    const normalized = email.trim().toLowerCase()

    function load() {
      mailOutbox().then(result => {
        if (!active) return
        if (!result.ok || !result.data?.enabled || !Array.isArray(result.data.messages)) {
          setCode('')
          return
        }
        let latest = ''
        for (const message of result.data.messages) {
          if (message.kind === kind && typeof message.to === 'string'
            && message.to.toLowerCase() === normalized && /^\d{6}$/.test(message.code ?? '')) {
            latest = message.code ?? ''
          }
        }
        if (latest) {
          setCode(latest)
          return
        }
        if (tries < 10) {
          tries++
          timer = window.setTimeout(load, 400)
        } else {
          setCode('')
        }
      })
    }

    load()
    return () => {
      active = false
      if (timer !== undefined) window.clearTimeout(timer)
    }
  }, [kind, email])

  if (!code) return null
  return (
    <div className="local-outbox" role="status">
      <div className="local-outbox-copy">
        <strong>{tr('로컬 테스트 발송함')}</strong>
        <span>{tr('이 주소로 보낸 인증번호를 여기에서 확인할 수 있어요.')}</span>
      </div>
      <code>{code}</code>
      <button type="button" onClick={() => onUseCode(code)}>{tr('이 코드 사용')}</button>
    </div>
  )
}
