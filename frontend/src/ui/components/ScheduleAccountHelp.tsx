import { lazy, Suspense, useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { hasSettingsProof } from '../../settingsProof'
import { api } from '../../api'
import { GoogleAccountPair } from './GoogleAccountPair'
import { SETTINGS_ROW, SETTINGS_ROW_ICON } from '../settingsStyles'
import './ScheduleAccountHelp.css'
import { tr, trRich } from '../../i18n'

const SettingsReauth = lazy(() => import('../../SettingsReauth'))

type PairProps = { email: string; disabled?: boolean }
type Props = PairProps & { onLogout: () => void | Promise<void>; variant?: 'link' | 'row' }
type DialogProps = (Props & { entry: 'help' }) | (PairProps & { entry: 'pair'; onLogout?: never; variant?: never })

type Summary = { activeCount: number; googleLinked: boolean }
const titles = {
  help: '기존 일정이 안 보이나요?',
  pair: '다른 아이디와 연동하기',
  logout: '로그아웃할까요?',
}

export function ScheduleAccountHelp(props: Props) {
  return <AccountDialog {...props} entry="help" />
}

export function GooglePairButton({ email, disabled }: PairProps) {
  return <AccountDialog entry="pair" email={email} disabled={disabled} />
}

function AccountDialog({ entry, email, onLogout, disabled, variant = 'link' }: DialogProps) {
  const [view, setView] = useState<keyof typeof titles | null>(null)
  const [busy, setBusy] = useState(false)
  const [verify, setVerify] = useState(false)
  function openPair() {
    if (hasSettingsProof()) setView('pair')
    else setVerify(true)
  }
  useEffect(() => {
    if (view !== 'pair') return
    function expire() {
      setBusy(false)
      setView(entry === 'help' ? 'help' : null)
      setVerify(true)
    }
    window.addEventListener('settings-proof-expired', expire)
    return () => window.removeEventListener('settings-proof-expired', expire)
  }, [view, entry])
  const [summary, setSummary] = useState<Summary | null>()
  const request = useRef(0)
  const trigger = useRef<HTMLButtonElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const open = view !== null

  useLayoutEffect(() => {
    if (!open) return
    const el = dialog.current!
    el.showModal()
    return () => el.close()
  }, [open])

  useLayoutEffect(() => {
    dialog.current?.querySelector('h2')?.focus()
  }, [view])

  async function showHelp() {
    const current = ++request.current
    setView('help')
    setSummary(undefined)
    const { ok, data } = await api<Summary>('GET', '/api/calendar/account-summary', undefined, { background: true })
    if (request.current !== current) return
    setSummary(ok && data && Number.isSafeInteger(data.activeCount) && data.activeCount >= 0
      && typeof data.googleLinked === 'boolean' ? data : null)
  }

  function dismiss() {
    if (busy) return
    request.current++
    dialog.current?.close()
    setView(null)
    trigger.current?.focus({ preventScroll: true })
  }

  async function switchAccount() {
    if (busy || !onLogout) return
    setBusy(true)
    try {
      await onLogout()
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open} disabled={disabled}
        className={entry === 'pair' ? 'btn-secondary google-pair-trigger'
          : variant === 'row' ? SETTINGS_ROW
            : 'min-h-10 self-start text-light-primary dark:text-dark-primary underline underline-offset-4'}
        onClick={entry === 'pair' ? openPair : showHelp}>
        {entry === 'help' && variant === 'row' ? (
          <>
            <span className={SETTINGS_ROW_ICON} aria-hidden="true">help</span>
            <span className="flex min-w-0 flex-col">
              <span className="font-body text-body-md font-medium">{tr(titles.help)}</span>
              <small className="mt-0.5 font-body text-body-sm font-normal text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('로그인한 계정과 Google 연결 상태를 확인해요')}
              </small>
            </span>
            <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">chevron_right</span>
          </>
        ) : (
          <span className="text-sm font-medium">{tr(titles[entry])}</span>
        )}
      </button>
      {verify && createPortal(<Suspense fallback={null}><SettingsReauth onCancel={() => setVerify(false)} onSuccess={() => {
        setVerify(false)
        setView('pair')
      }} /></Suspense>, document.body)}
      {view && createPortal(
        <dialog ref={dialog} role="dialog" aria-modal="true" aria-labelledby={titleId}
          className="schedule-account m-auto rounded-2xl bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface shadow-xl backdrop:bg-black/45"
          onCancel={e => { e.preventDefault(); dismiss() }}
          onKeyDown={e => {
            e.stopPropagation()
            if (e.key === 'Escape') { e.preventDefault(); dismiss() }
          }}
          onClick={e => { if (e.target === e.currentTarget) dismiss() }}>
          <div className="account-stack p-4 sm:p-5">
            <div className="flex items-center justify-between gap-2">
              <h2 id={titleId} tabIndex={-1} className="text-lg font-semibold outline-none">{tr(titles[view])}</h2>
              <button type="button" className="account-close" aria-label={entry === 'pair' ? tr('연동 창 닫기') : tr('도움말 닫기')} disabled={busy} onClick={dismiss}>
                <span className="material-symbols-outlined" aria-hidden="true">close</span>
              </button>
            </div>
            {view === 'help' && <>
              <div className="account-note">
                <p>{tr('현재 로그인 이메일')}</p>
                <bdi className="block font-semibold">{email}</bdi>
                <p role="status" className="mt-1">
                  {summary === undefined ? tr('일정 수와 Google 연결 상태를 확인하고 있어요.')
                    : summary === null ? tr('일정 수와 Google 연결 상태를 확인하지 못했어요.')
                    : tr('이 계정의 전체 개인 일정 {0}건 · Google {1}', summary.activeCount, summary.googleLinked ? tr('연결됨') : tr('미연결'))}
                </p>
              </div>
              <p>{tr('Google로 따로 가입했다면 아래에서 기존 아이디를 연동해 일정을 열 수 있어요.')}</p>
              {summary?.googleLinked === false && <p>{trRich('Google로 아직 가입하지 않았다면 {0}에서 가입 이메일과 다른 Google 계정도 연결할 수 있어요.', <strong>{tr('설정 > Google 계정 연결하기')}</strong>)}</p>}
              <button type="button" className="account-action" onClick={openPair}>{tr(titles.pair)}</button>
              <button type="button" className="account-action account-secondary" onClick={() => setView('logout')}>
                {tr('로그아웃 후 기존 계정으로 로그인')}
              </button>
              <p className="account-hint">{trRich('기존 계정이 맞다면 {0}의 월과 라벨을 확인해 주세요.', <strong>{tr('내 달력')}</strong>)}{summary?.activeCount === 0 && <> {trRich('{0}도 확인할 수 있어요.', <strong>{tr('일정 도구 > 휴지통')}</strong>)}</>}</p>
            </>}
            {view === 'pair' && <GoogleAccountPair key={email} email={email} onBusy={setBusy}
              onBack={entry === 'pair' ? dismiss : () => setView('help')} />}
            {view === 'logout' && <>
              <p>{tr('먼저 작업을 저장해 주세요. 로그아웃하면 이 탭의 저장하지 않은 초안이 삭제되고 다른 탭도 로그아웃돼요.')}</p>
              <button type="button" className="account-action" disabled={busy} onClick={switchAccount}>
                {busy ? tr('로그아웃 중...') : tr('로그아웃')}
              </button>
              <button type="button" className="account-back" disabled={busy} onClick={() => setView('help')}>{tr('취소')}</button>
            </>}
          </div>
        </dialog>,
        document.body,
      )}
    </>
  )
}
