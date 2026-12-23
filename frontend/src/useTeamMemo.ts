import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { tr } from './i18n'

type Memo = { text: string; revision: number }
type Phase = 'loading' | 'ready' | 'saving' | 'saved' | 'failed' | 'conflict' | 'left' | 'denied'
type State = { key: string; base?: Memo; draft: string; phase: Phase; unsaved?: State }

export function useTeamMemo(userId: number, teamId: number | undefined, visible: boolean) {
  const key = userId + '/' + teamId
  const [state, setState] = useState<State>({ key, draft: '', phase: 'loading' })
  const version = useRef(0)
  const pending = useRef<'read' | 'write' | null>(null)
  if (state.key !== key) {
    // 팀 정보를 잠깐 못 읽어 팀이 비었다가 같은 팀으로 돌아오면 쓰던 글을 되살린다.
    // 계정이 바뀌면 남기지 않는다.
    const unsaved = !state.key.startsWith(userId + '/') ? undefined
      : state.base && state.draft !== state.base.text ? { ...state, unsaved: undefined } : state.unsaved
    setState(unsaved?.key === key ? { ...unsaved, phase: 'ready' } : { key, draft: '', phase: 'loading', unsaved })
  }
  const current = state.key === key ? state : undefined
  const dirty = !!current?.base && current.draft !== current.base.text
  const phase = current?.phase ?? 'loading'

  useLayoutEffect(() => {
    version.current++
    pending.current = null
  }, [key])

  const request = useCallback(async (change?: Memo, discard = false) => {
    if (!teamId || pending.current === 'write' || (pending.current && !change && !discard)) return
    const token = ++version.current
    pending.current = change || discard ? 'write' : 'read'
    const result = await api<Memo>(change ? 'PUT' : 'GET', '/api/teams/' + teamId + '/memo', change, { background: !change })
    if (token !== version.current) return
    pending.current = null
    setState(prev => {
      if (prev.key !== key) return prev
      if (result.status === 401 || result.code === ACCOUNT_CHANGED) {
        return { key, draft: '', phase: 'denied' }
      }
      // 팀에서 빠져도 내가 고치던 글만 복사할 수 있게 남긴다.
      if (result.status === 403) {
        return prev.base && prev.draft !== prev.base.text ? { ...prev, phase: 'left' } : { key, draft: '', phase: 'left' }
      }
      if (result.status === 409) return { ...prev, phase: 'conflict' }
      const data = result.data
      if (!result.ok || !data || typeof data.text !== 'string' || !Number.isSafeInteger(data.revision)) {
        return { ...prev, phase: 'failed' }
      }
      if (!change && !discard && prev.base && prev.draft !== prev.base.text) {
        if (data.revision !== prev.base.revision) return { ...prev, phase: 'conflict' }
        return prev.phase === 'left' ? { ...prev, phase: 'ready' } : prev
      }
      return { key, base: data, draft: data.text, phase: change ? 'saved' : 'ready' }
    })
  }, [key, teamId])

  useEffect(() => {
    if (!visible || !teamId) return
    const refresh = () => { if (!document.hidden) void request() }
    void request()
    const timer = window.setInterval(refresh, 20000)
    window.addEventListener('focus', refresh)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
    }
  }, [request, visible, teamId])

  useEffect(() => {
    if (!dirty) return
    const warn = (event: BeforeUnloadEvent) => { event.preventDefault(); event.returnValue = true }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])

  return {
    dirty, phase, text: current?.draft ?? '', disabled: !current?.base || phase === 'saving' || phase === 'loading',
    edit: (draft: string) => setState(prev => prev.key === key && prev.base && prev.phase !== 'saving' && prev.phase !== 'left'
      ? { ...prev, draft, phase: prev.phase === 'conflict' ? 'conflict' : 'ready' } : prev),
    save: () => {
      if (!dirty || !current?.base || phase === 'conflict' || phase === 'left' || pending.current === 'write') return
      setState(prev => ({ ...prev, phase: 'saving' }))
      void request({ text: current.draft, revision: current.base.revision })
    },
    reload: () => {
      if (!teamId || pending.current === 'write' || (dirty && !window.confirm(tr('저장하지 않은 변경 사항을 버릴까요?')))) return
      setState(prev => ({ ...prev, phase: 'loading' }))
      void request(undefined, true)
    },
  }
}
