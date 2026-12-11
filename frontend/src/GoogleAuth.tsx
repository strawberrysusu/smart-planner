import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { getCurrentUserId, googleConfig, googleLink, googleLogin, googleNonce, googleStatus, type User } from './api'
import { loadGoogleIdentity, renderGooglePopup } from './googleIdentity'
import { GoogleEntryButton, UnavailableGoogleLogin } from './GoogleLoginEntry'

type Props = { purpose: 'login'; rememberMe: boolean; onLoggedIn: (user: User) => void; onBusyChange: (busy: boolean) => void }
  | { purpose: 'link'; userId: number }
type Stage = 'idle' | 'preparing' | 'ready' | 'sending' | 'error' | 'linked'

export default function GoogleAuth(props: Props) {
  const [clientId, setClientId] = useState<string | null>(null)
  const [configError, setConfigError] = useState('')
  const [reload, setReload] = useState(0)
  const [stage, setStage] = useState<Stage>('idle')
  const [error, setError] = useState('')
  const host = useRef<HTMLDivElement>(null)
  const generation = useRef(0)
  const latest = useRef(props)
  const expectedId = props.purpose === 'link' ? props.userId : null
  // 팝업을 연 후 변경한 로그인 유지 값도 반영한다. 이전 화면·버튼의 콜백은 무효다.
  useLayoutEffect(() => { latest.current = props })
  useLayoutEffect(() => () => { generation.current++ }, [expectedId])

  useEffect(() => {
    let active = true
    async function load() {
      const result = await googleConfig()
      if (!active || getCurrentUserId() !== expectedId) return
      if (!result.ok || typeof result.data?.enabled !== 'boolean') {
        setConfigError(result.message || '로그인 옵션을 확인하지 못했어요.')
        return
      }
      const id = result.data.enabled && typeof result.data.clientId === 'string' ? result.data.clientId.trim() : ''
      if (result.data.enabled && !id) {
        setConfigError('Google 로그인 설정을 확인하지 못했어요.')
        return
      }
      if (id && expectedId !== null) {
        const status = await googleStatus()
        if (!active || getCurrentUserId() !== expectedId) return
        if (!status.ok || typeof status.data?.linked !== 'boolean') {
          setConfigError(status.message || 'Google 연결 상태를 확인하지 못했어요.')
          return
        }
        if (status.data.linked) setStage('linked')
      }
      setClientId(id)
    }
    void load()
    return () => { active = false }
  }, [expectedId, reload])

  async function start() {
    if (!clientId || !host.current || getCurrentUserId() !== expectedId) return
    const seq = ++generation.current
    const current = () => generation.current === seq && getCurrentUserId() === expectedId
    host.current.replaceChildren()
    setError('')
    setStage('preparing')
    function fail(message: string) {
      if (!current()) return
      generation.current++
      host.current?.replaceChildren()
      setError(message)
      setStage('error')
    }
    async function accept(credential: string) {
      if (!current()) return
      if (!credential) return fail('Google 계정 확인을 마치지 못했어요. 다시 시도해 주세요.')
      setStage('sending')
      host.current?.replaceChildren()
      const context = latest.current
      if (context.purpose === 'login') {
        context.onBusyChange(true)
        const result = await googleLogin(credential, context.rememberMe)
        if (!current()) return
        context.onBusyChange(false)
        if (result.ok && result.data !== null) context.onLoggedIn(result.data)
        else fail(result.message || 'Google 로그인에 실패했어요.')
      } else {
        const result = await googleLink(credential)
        if (!current()) return
        if (result.ok && result.status === 204) setStage('linked')
        else fail(result.message || 'Google 계정을 연결하지 못했어요.')
      }
    }
    try {
      const sdk = await loadGoogleIdentity()
      if (!current()) return
      const result = await googleNonce(props.purpose)
      if (!current() || !host.current) return
      if (!result.ok || !result.data?.nonce) return fail(result.message || '인증을 준비하지 못했어요. 다시 시도해 주세요.')
      setStage('ready')
      renderGooglePopup(sdk, host.current, clientId, result.data.nonce, accept)
    } catch (err) {
      fail(err instanceof Error ? err.message : 'Google 버튼을 준비하지 못했어요. 다시 시도해 주세요.')
    }
  }

  const link = props.purpose === 'link'
  if (configError) {
    const retry = <button type="button" className="btn-secondary" onClick={() => { setConfigError(''); setClientId(null); setReload(n => n + 1) }}>{link ? '연결 상태 다시 확인' : '로그인 옵션 다시 확인'}</button>
    return link ? <div className="google-auth"><p className="error" role="alert">{configError}</p>{retry}</div>
      : <UnavailableGoogleLogin hint={configError} error retry={retry} />
  }
  if (!clientId) return link ? null : <UnavailableGoogleLogin hint={clientId === null ? 'Google 로그인 사용 여부를 확인하고 있어요.' : '지금은 Google 로그인을 사용할 수 없어요. 이메일로 로그인해 주세요.'} />
  return (
    <section className={link ? 'panel google-auth' : 'google-auth'} aria-label={link ? 'Google 계정 연결' : 'Google 로그인'}>
      {link && <h2>Google 계정 연결</h2>}
      {!link && stage !== 'ready' && <GoogleEntryButton onClick={start} disabled={stage !== 'idle'} />}
      <div className="google-button-host" ref={host} />
      {stage !== 'linked' && <p className="sub small">{link ? '현재 회원과 이메일이 같은 본인 Google 계정을 선택하세요. 연결해도 기존 비밀번호는 바뀌지 않아요.'
        : '처음이면 Google 계정으로 가입돼요. 기존 이메일 회원은 먼저 비밀번호로 로그인한 뒤 설정에서 연결하세요.'}</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {stage === 'linked' ? <p role="status">Google 계정이 연결되어 있어요.</p> : <>
        {stage === 'preparing' && <p role="status">Google 버튼을 준비하고 있어요.</p>}
        {stage === 'sending' && <p role="status">Google 계정을 확인하고 있어요.</p>}
        {stage === 'ready' && <p className="sub small">위 버튼에서 계정을 선택하세요. 팝업을 닫았거나 버튼이 보이지 않으면 새로 불러올 수 있어요.</p>}
        {((link && stage === 'idle') || stage === 'ready' || stage === 'error') && (
          <button type="button" className="btn-secondary" onClick={start}>
            {stage === 'error' ? '다시 시도' : stage === 'ready' ? '버튼 새로 불러오기' : 'Google 계정 연결하기'}
          </button>
        )}
      </>}
    </section>
  )
}
