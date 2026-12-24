import { useEffect, useRef, useState } from 'react'
import { getCurrentUserId, type Logout } from './api'
import { tr } from './i18n'
import { hasSettingsProof } from './settingsProof'
import type { SocialProvider } from './socialCallback'
import type { SettingsData } from './types'
import { confirmDialog } from './ui/confirmDialog'

type Props = Pick<SettingsData, 'user' | 'socialLogins'> & { onLogout: Logout; onRecheck: () => void }

export default function SocialLoginSettings({ user, socialLogins, onLogout, onRecheck }: Props) {
  const [busy, setBusy] = useState(false)
  const dialog = useRef<AbortController | null>(null)
  useEffect(() => () => dialog.current?.abort(), [])

  const linked = (['kakao', 'naver'] as const).filter(provider => socialLogins?.providers.includes(provider))
  if (!socialLogins || !linked.length) return null
  const names = { kakao: tr('카카오'), naver: tr('네이버') }
  const verified = () => getCurrentUserId() === user.id && hasSettingsProof()

  async function unlink(provider: SocialProvider) {
    if (dialog.current || !verified()) return
    const controller = new AbortController()
    dialog.current = controller
    setBusy(true)
    try {
      const confirmed = await confirmDialog({
        signal: controller.signal,
        title: tr('{0} 로그인 연결을 해제할까요?', names[provider]),
        message: user.email + '\n\n' + tr('펜타스크에서만 {0} 로그인 연결을 해제하고 모든 기기에서 로그아웃해요. 계정과 저장한 자료는 유지돼요. 동의 철회는 {0}에서 별도로 진행해 주세요.', names[provider]),
        confirmLabel: tr('{0} 로그인 연결 해제', names[provider]),
        danger: true,
      })
      if (confirmed && !controller.signal.aborted && verified()) await onLogout(`unlink-${provider}`)
    } finally {
      dialog.current = null
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  return (
    <section className="panel" aria-labelledby="social-logins-title">
      <h2 id="social-logins-title">{tr('연결된 간편 로그인')}</h2>
      {socialLogins.passwordRequired ? <>
        <p className="sub small">{tr('{0} 연결을 해제하기 전에 펜타스크 비밀번호로 다시 로그인할 수 있는지 확인해 주세요.', linked.map(p => names[p]).join(' · '))}</p>
        <p className="sub small">{tr('비밀번호를 모르거나 만든 적이 없다면 로그아웃 후 비밀번호 찾기에서 설정해 주세요.')}</p>
        <button type="button" className="btn-secondary" onClick={() => { if (verified()) onRecheck() }}>
          {tr('펜타스크 비밀번호로 다시 확인')}
        </button>
      </> : linked.map(provider => (
        <button key={provider} type="button" className="btn-secondary" disabled={busy} onClick={() => unlink(provider)}>
          {tr('{0} 로그인 연결 해제', names[provider])}
        </button>
      ))}
    </section>
  )
}
