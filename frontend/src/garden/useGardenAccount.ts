import { useCallback, useEffect, useRef, useState } from 'react'
import { currentLanguage } from '../i18n'
import { api, getCurrentUserId } from '../api'
import { restoreGarden, startGarden, type Garden, type Item } from './garden'

type State = { revision: number; garden: Garden; limit: number }
export type Command =
  | { kind: 'buy' | 'wear'; item: Item[0] }
  | { kind: 'settings'; limit: number; low: number; high: number }
  | { kind: 'settle'; from: string; loads: number[] }

export function useGardenAccount(
  user: number,
  today: string,
  saved: Garden | undefined,
  limit: number,
  setLimit: (n: number) => void,
  canImport: boolean,
  onlineRetryKey: number,
) {
  const [seed] = useState(() => ({ garden: saved ? restoreGarden(saved) : startGarden(today, limit), limit }))
  const [state, setState] = useState<State>({ ...seed, revision: 0 })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const version = useRef(0)
  const writing = useRef(false)
  const generation = useRef(0)

  const sync = useCallback(
    async (command?: Command) => {
      if (writing.current || getCurrentUserId() !== user) return
      const ticket = ++generation.current
      const valid = () => ticket === generation.current && getCurrentUserId() === user
      if (command) {
        writing.current = true
        setBusy(true)
      }
      try {
        const read = () => api<State>('GET', '/api/garden', undefined, { background: true })
        let result = command
          ? await api<State>(
              'POST',
              '/api/garden',
              { ...command, revision: version.current },
              { background: command.kind === 'settle' },
            )
          : await read()
        if (!valid()) return
        const conflict = command && result.status === 409
        if (conflict) result = await read()
        if (!valid()) return
        if (result.ok && result.data?.revision === 0 && canImport && !version.current) {
          result = await api<State>(
            'POST',
            '/api/garden',
            { kind: 'init', initial: seed.garden, limit: seed.limit },
            { background: true },
          )
        }
        if (!valid()) return
        const data = result.data
        if (!result.ok || !data?.garden || !data.revision) {
          setError(
            result.message ||
              { ko: '동기화할 수 없어요.', en: 'Sync unavailable', ja: '同期できません。' }[currentLanguage()],
          )
          return
        }
        if (data.revision > version.current) {
          version.current = data.revision
          setState(data)
          setLimit(data.limit)
        }
        setError(
          conflict && command.kind !== 'settle'
            ? {
                ko: '다른 기기에서 변경했어요. 다시 시도해 주세요.',
                en: 'Updated on another device. Please try again.',
                ja: '他の端末で変更されました。もう一度お試しください。',
              }[currentLanguage()]
            : '',
        )
      } finally {
        if (command) {
          writing.current = false
          if (valid()) setBusy(false)
        }
      }
    },
    [user, seed, setLimit, canImport],
  )

  useEffect(() => {
    const tickets = generation
    return () => {
      tickets.current++
    }
  }, [])
  useEffect(() => {
    let active = true
    queueMicrotask(() => {
      if (active) void sync()
    })
    const refresh = () => {
      if (!document.hidden) void sync()
    }
    const timer = window.setInterval(refresh, 30000)
    window.addEventListener('focus', refresh)
    document.addEventListener('visibilitychange', refresh)
    return () => {
      active = false
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [sync, onlineRetryKey])
  return { garden: state.garden, ready: !!state.revision && !busy && !error, error, sync }
}
