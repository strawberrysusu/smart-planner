import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { tr } from './i18n'

type Memo = { text: string; revision: number }
type Phase = 'loading' | 'ready' | 'saving' | 'saved' | 'failed' | 'conflict' | 'left' | 'denied'
type Draft = { key: string; base: Memo; draft: string }
type State = { key: string; base?: Memo; draft: string; phase: Phase; kept: Draft[] }

export function useTeamMemo(userId: number, teamId: number | undefined, visible: boolean, teamIds?: number[]) {
  const key = userId + '/' + teamId
  const [state, setState] = useState<State>({ key, draft: '', phase: 'loading', kept: [] })
  const version = useRef(0)
  const pending = useRef<'read' | 'write' | null>(null)
  if (state.key !== key) {
    // 다른 팀을 보거나 팀 정보를 잠깐 못 읽었다가 같은 팀으로 돌아오면 쓰던 글을 되살린다.
    // 계정이 바뀌면 남기지 않는다.
    const { base, draft } = state
    const kept = !state.key.startsWith(userId + '/') ? []
      : base && draft !== base.text ? [...state.kept, { key: state.key, base, draft }] : state.kept
    const back = kept.find(item => item.key === key)
    setState({
      key, base: back?.base, draft: back?.draft ?? '', phase: back ? 'ready' : 'loading',
      kept: kept.filter(item => item.key !== key),
    })
  }
  const current = state.key === key ? state : undefined
  const dirty = !!current?.base && current.draft !== current.base.text
  const phase = current?.phase ?? 'loading'
  // 빠진 팀의 메모는 다시 열 수 없으므로 저장하지 않은 글로 세지 않는다.
  const unsaved = dirty || !!current?.kept.some(item => !teamIds || teamIds.some(id => item.key === userId + '/' + id))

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
        return { key, draft: '', phase: 'denied', kept: [] }
      }
      // 팀에서 빠져도 내가 고치던 글만 복사할 수 있게 남긴다.
      if (result.status === 403) {
        return prev.base && prev.draft !== prev.base.text ? { ...prev, phase: 'left' } : { key, draft: '', phase: 'left', kept: prev.kept }
      }
      if (result.status === 409) return { ...prev, phase: 'conflict' }
      const data = result.data
      if (!result.ok || !data || typeof data.text !== 'string' || !Number.isSafeInteger(data.revision)) {
        return { ...prev, phase: 'failed' }
      }
      if (!change && !discard && prev.base && prev.draft !== prev.base.text && prev.draft !== data.text) {
        if (data.revision !== prev.base.revision) return { ...prev, phase: 'conflict' }
        return prev.phase === 'left' ? { ...prev, phase: 'ready' } : prev
      }
      return { key, base: data, draft: data.text, phase: change ? 'saved' : 'ready', kept: prev.kept }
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
    if (!unsaved) return
    const warn = (event: BeforeUnloadEvent) => { event.preventDefault(); event.returnValue = true }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [unsaved])

  return {
    dirty, unsaved, phase, text: current?.draft ?? '', disabled: !current?.base || phase === 'saving' || phase === 'loading',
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
