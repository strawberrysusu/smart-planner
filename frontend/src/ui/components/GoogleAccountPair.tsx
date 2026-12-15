import { useCallback, useId, useLayoutEffect, useRef, useState, type SubmitEvent } from 'react'
import { api, getCurrentUserId, googleConfig, googleNonce, type ApiResult, type User } from '../../api'
import { loadGoogleIdentity, renderGooglePopup } from '../../googleIdentity'
import { tr, trRich } from '../../i18n'

type Pair = { linked: true; role: 'primary' | 'alternate'; otherEmail: string; pairId: number }
type Status = Pair | { linked: false; role: null; otherEmail: null; pairId: null }
type Stage = 'checking' | 'preparing' | 'google' | 'credentials' | 'retry' | 'failed' | 'linked' | 'unpair' | 'done'
type Props = { email: string; onBusy: (busy: boolean) => void; onBack: () => void }
const pairPath = '/api/auth/google/pair'

function reloadAccount() {
  try {
    if (typeof BroadcastChannel !== 'undefined') {
      const channel = new BroadcastChannel('smart-planner-account')
      channel.postMessage('changed')
      channel.close()
    }
  } finally {
    window.location.reload()
  }
}

export function GoogleAccountPair({ email, onBusy, onBack }: Props) {
  const [stage, setStage] = useState<Stage>('checking')
  const [pair, setPair] = useState<Pair | null>(null)
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const locked = useRef(false)
  const status = useRef<Promise<ApiResult<Status>> | null>(null)
  const account = useRef(getCurrentUserId())
  const generation = useRef(0)
  const credential = useRef('')
  const host = useRef<HTMLDivElement>(null)
  const password = useRef<HTMLInputElement>(null)
  const address = useRef<HTMLInputElement>(null)
  const remember = useRef<HTMLInputElement>(null)
  const feedback = useRef<HTMLParagraphElement>(null)
  const hintId = useId()

  const current = useCallback((seq: number) => {
    return generation.current === seq && account.current !== null && getCurrentUserId() === account.current
  }, [])

  const prepare = useCallback(async () => {
    if (locked.current || !current(generation.current)) return
    const seq = ++generation.current
    credential.current = ''
    if (password.current) password.current.value = ''
    host.current?.replaceChildren()
    setError('')
    setStage('preparing')
    function retry(message: string) {
      if (!current(seq)) return
      generation.current++
      setError(message)
      setStage('retry')
    }
    try {
      const config = await googleConfig()
      if (!current(seq)) return
      const id = config.data?.clientId
      if (!config.ok || !config.data?.enabled || typeof id !== 'string' || !id.trim()) {
        return retry(tr('지금은 Google 로그인을 사용할 수 없어요. 잠시 후 다시 시도해 주세요.'))
      }
      const sdk = await loadGoogleIdentity()
      if (!current(seq)) return
      const result = await googleNonce('pair')
      if (!current(seq) || !host.current) return
      if (!result.ok || typeof result.data?.nonce !== 'string' || !result.data.nonce.trim()) return retry(result.message || tr('Google 인증을 준비하지 못했어요.'))
      setStage('google')
      renderGooglePopup(sdk, host.current, id.trim(), result.data.nonce, value => {
        if (!current(seq)) return
        if (typeof value !== 'string' || !value.trim()) return retry(tr('Google 계정을 다시 확인해 주세요.'))
        generation.current++
        host.current?.replaceChildren()
        credential.current = value
        setStage('credentials')
      })
    } catch {
      retry(tr('Google 버튼을 불러오지 못했어요. 네트워크나 브라우저 설정을 확인해 주세요.'))
    }
  }, [current])

  useLayoutEffect(() => {
    const seq = ++generation.current
    status.current ??= api<Status>('GET', pairPath)
    void status.current.then(({ ok, data, status }) => {
      if (!current(seq)) return
      if (ok && status === 200 && data?.linked === false && data.role === null && data.otherEmail === null && data.pairId === null) {
        void prepare()
      } else if (ok && status === 200 && data?.linked === true && (data.role === 'primary' || data.role === 'alternate')
        && typeof data.otherEmail === 'string' && data.otherEmail.trim() && Number.isSafeInteger(data.pairId) && data.pairId > 0) {
        setPair(data)
        setStage('linked')
      } else {
        setStage('failed')
        setError(tr('연동 상태를 확인하지 못했어요. 창을 닫고 다시 열어 주세요.'))
      }
    })
  }, [current, prepare])

  useLayoutEffect(() => () => {
    generation.current++
    credential.current = ''
  }, [])

  useLayoutEffect(() => {
    const field = password.current
    return () => { if (field) field.value = '' }
  }, [stage])

  useLayoutEffect(() => {
    if (stage === 'credentials') address.current?.focus()
    else if (error || stage === 'unpair' || stage === 'done') feedback.current?.focus()
    if (stage === 'done' && pair?.role === 'alternate') {
      const timer = window.setTimeout(reloadAccount, 2000)
      return () => window.clearTimeout(timer)
    }
  }, [stage, error, pair])

  function lock(value: boolean) {
    locked.current = value
    setSending(value)
    onBusy(value)
  }

  async function connect(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const input = password.current
    const existing = address.current?.value.trim()
    const seq = generation.current
    if (!current(seq) || locked.current || !input?.value || !existing || !credential.current) return
    lock(true)
    const response = api<User>('POST', pairPath, {
      credential: credential.current, email: existing, password: input.value, rememberMe: !!remember.current?.checked,
    })
    input.value = ''
    credential.current = ''
    const result = await response
    if (!current(seq)) return
    const user = result.data
    if (result.ok && result.status === 200 && user && Number.isSafeInteger(user.id)
      && user.id > 0 && typeof user.email === 'string' && user.email.toLowerCase() === existing.toLowerCase()
      && typeof user.nickname === 'string') {
      reloadAccount()
      return
    }
    lock(false)
    const uncertain = result.status === 0 || result.ok
    setStage(uncertain ? 'failed' : 'retry')
    setError(uncertain ? tr('연동 결과를 확인하지 못했어요. 새로고침 후 연동 상태를 확인해 주세요.')
      : result.status === 401 ? tr('계정 확인에 실패했어요. Google 계정부터 다시 확인한 뒤 기존 펜타스크 이메일과 비밀번호를 입력해 주세요.')
      : result.message || tr('연동하지 못했어요. Google 계정부터 다시 확인해 주세요.'))
  }

  async function unpair() {
    if (!pair || locked.current || !current(generation.current)) return
    const seq = ++generation.current
    lock(true)
    const result = await api<null>('POST', '/api/auth/google/unpair', { pairId: pair.pairId })
    if (!current(seq)) return
    if (result.ok && result.status === 204) {
      setStage('done')
      if (pair.role === 'primary') lock(false)
    } else {
      lock(false)
      setStage('failed')
      setError(result.message || tr('해제 결과를 확인하지 못했어요. 창을 닫고 다시 열어 주세요.'))
    }
  }

  return <>
    {stage === 'checking' && <p role="status">{tr('연동 상태를 확인하고 있어요.')}</p>}
    {error && <p ref={feedback} tabIndex={-1} className="account-error" role="alert">{error}</p>}
    {(stage === 'preparing' || stage === 'google' || stage === 'credentials') && <>
      <p className="account-note">{tr('연동하면 Google 로그인 시 두 계정 중 하나를 선택할 수 있어요. 일정과 팀은 합치지 않고 각각 그대로 보관해요.')}</p>
      {stage !== 'credentials' && <p><strong>{tr('1 / 2 · Google 계정 확인')}</strong><br />{tr('펜타스크에 로그인할 때 사용한 Google 계정을 다시 선택해 주세요.')}</p>}
    </>}
    {stage === 'preparing' && <p role="status">{tr('Google 버튼을 준비하고 있어요.')}</p>}
    <div ref={host} className="account-google" hidden={stage !== 'preparing' && stage !== 'google'} />
    {(stage === 'google' || stage === 'retry') && <button type="button" className="account-back" onClick={prepare}>
      {stage === 'retry' ? tr('Google 계정 다시 확인') : tr('Google 버튼 새로 불러오기')}
    </button>}
    {stage === 'credentials' && <form className="account-stack" onSubmit={connect}>
      <p><strong>{tr('2 / 2 · 기존 일정이 있는 계정 확인')}</strong><br />{tr('현재 로그인: ')}<bdi>{email}</bdi></p>
      <label>{tr('기존 펜타스크 이메일')}
        <input type="email" ref={address} autoComplete="username" autoCapitalize="none" required disabled={sending} />
      </label>
      <label>{tr('기존 펜타스크 비밀번호')}
        <input type="password" ref={password} autoComplete="current-password" aria-describedby={hintId} required disabled={sending} />
      </label>
      <p id={hintId} className="account-hint">{tr('네이버나 Google 비밀번호가 아닌 기존 펜타스크 비밀번호를 입력해 주세요.')}</p>
      <label className="account-remember"><input type="checkbox" ref={remember} disabled={sending} />{tr('이 기기에서 로그인 유지')}</label>
      <p>{tr('연동하면 기존 계정으로 이동해요. 먼저 모든 탭에서 작성 중인 초안을 저장해 주세요.')}</p>
      <button type="submit" className="account-action" disabled={sending}>{sending ? tr('연동 중...') : tr('연동하고 기존 일정 열기')}</button>
      <button type="button" className="account-back" disabled={sending} onClick={prepare}>{tr('다른 Google 계정 선택')}</button>
    </form>}
    {pair && (stage === 'linked' || stage === 'unpair') && <>
      <div className="account-note">
        <p>{tr('현재 계정 · ')}<bdi>{email}</bdi></p>
        <p>{tr('연동된 계정 · ')}<strong><bdi>{pair.otherEmail}</bdi></strong></p>
      </div>
      {stage === 'linked' ? <>
        <p>{tr('Google로 로그인할 때 사용할 계정을 선택할 수 있어요. 두 계정의 일정과 팀은 각각 보관돼요.')}</p>
        <button type="button" className="account-action account-secondary" onClick={() => setStage('unpair')}>{tr('연동 해제')}</button>
      </> : <>
        <p ref={feedback} tabIndex={-1}><strong>{tr('연동을 해제할까요?')}</strong><br />{trRich('기존 이메일 계정({0})이 모든 기기에서 로그아웃돼요. 두 계정과 자료는 그대로 남아요.', <bdi>{pair.role === 'alternate' ? email : pair.otherEmail}</bdi>)}</p>
        <p>{tr('{0}해제하기 전에 작성 중인 초안을 저장해 주세요.', pair.role === 'alternate' && tr('현재 탭도 로그아웃돼요. '))}</p>
        <button type="button" className="account-action account-danger" disabled={sending} onClick={unpair}>{sending ? tr('해제 중...') : tr('연동 해제 확인')}</button>
      </>}
    </>}
    {stage === 'done' && <p ref={feedback} tabIndex={-1} role="status">{tr('연동을 해제했어요. 두 계정과 자료는 그대로 남아 있어요. {0}', pair?.role === 'alternate' && tr('로그인 화면으로 이동해요.'))}</p>}
    {!(stage === 'done' && sending) && <button type="button" className="account-back" disabled={sending} onClick={onBack}>
      {stage === 'done' || stage === 'linked' || stage === 'failed' ? tr('확인') : tr('취소')}
    </button>}
  </>
}
