import { useEffectEvent, useLayoutEffect, useRef, useState } from 'react'
import { getCurrentUserId, recoverAccount, type RecoveryChallenge, type User } from './api'
import { tr } from './i18n'
import { recoveryDeadline } from './recoveryDeadline'
import './AccountRecovery.css'

type Props = {
  challenge: RecoveryChallenge
  onBack: (error?: string) => void
  onLoggedIn: (user: User) => void
}

export default function AccountRecovery({ challenge, onBack, onLoggedIn }: Props) {
  const title = useRef<HTMLHeadingElement>(null)
  const locked = useRef(false)
  const [sending, setSending] = useState(false)
  const expire = useEffectEvent(() => {
    if (locked.current) return
    locked.current = true
    onBack(tr('계정 복구 확인이 만료되었어요. 다시 로그인해 주세요.'))
  })

  useLayoutEffect(() => {
    title.current?.focus()
    const timer = setTimeout(expire, 5 * 60_000)
    window.addEventListener('pagehide', expire)
    return () => {
      clearTimeout(timer)
      window.removeEventListener('pagehide', expire)
    }
  }, [])

  async function restore() {
    if (locked.current || getCurrentUserId() !== null) return
    locked.current = true
    setSending(true)
    const result = await recoverAccount(challenge.recoveryTicket)
    if (!title.current || getCurrentUserId() !== null) return
    const user = result.data
    if (result.ok && result.status === 200 && user && Number.isSafeInteger(user.id)
      && typeof user.email === 'string' && typeof user.nickname === 'string') {
      onLoggedIn(user)
    } else if (result.code === 'ACCOUNT_RECOVERY_CLOSED') {
      onBack(tr('탈퇴 취소 기한이 지났어요.'))
    } else if (result.code === 'ACCOUNT_RECOVERY_EXPIRED') {
      onBack(tr('계정 복구 확인이 만료되었어요. 다시 로그인해 주세요.'))
    } else {
      onBack(tr('복구 결과를 확인하지 못했어요. 다시 로그인해 주세요.'))
    }
  }

  return <section className="account-recovery" aria-labelledby="account-recovery-title">
    <h2 ref={title} id="account-recovery-title" tabIndex={-1} className="email-login-title">
      {tr('탈퇴 신청을 취소할까요?')}
    </h2>
    <p className="email-login-lead">{tr('복구 기한이 지나면 계정과 개인 자료가 영구 삭제돼요.')}</p>
    <p className="email-login-status">
      {tr('복구 기한 (한국 시간)')}
      <time dateTime={challenge.scheduledFor + '+09:00'}>{recoveryDeadline(challenge.scheduledFor)}</time>
    </p>
    <p className="email-login-lead">{tr('기존 일정과 할 일은 복구되지만, 팀에는 다시 가입해야 해요.')}</p>
    <button type="button" disabled={sending} onClick={restore}>
      {sending ? tr('계정을 복구하고 있어요.') : tr('계정 복구하고 로그인')}
    </button>
    <button type="button" className="auth-email-back" disabled={sending} onClick={() => {
      if (!locked.current) onBack()
    }}>{tr('탈퇴 신청 유지')}</button>
  </section>
}
