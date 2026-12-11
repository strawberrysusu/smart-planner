import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { restoreSchedule } from './trashUndo'

type Item = { id: number; date: string; endDate: string | null; title: string; revision: number; expiresAt: string }
type Page = { items: Item[]; hasMore: boolean }
export function TrashPanel({ onChanged }: { scheduleId: number | null; onChanged: () => void }) {
  const [page, setPage] = useState(0)
  const [refresh, setRefresh] = useState(0)
  const [data, setData] = useState<Page | null>(null)
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const restoring = useRef(false)
  useEffect(() => {
    let current = true
    setData(null); setLoading(true); setError('')
    void api<Page>('GET', `/api/calendar/trash?page=${page}`).then(result => {
      if (!current) return
      setLoading(false)
      if (result.ok && result.data) { setData(result.data); if (page > 0 && !result.data.items.length) setPage(page - 1) }
      else setError(result.message)
    })
    return () => { current = false }
  }, [page, refresh])
  async function restore(item: Item) {
    if (restoring.current) return
    restoring.current = true; setBusy(true); setError(''); setNotice('')
    const result = await restoreSchedule(item.id, item.revision)
    restoring.current = false; setBusy(false)
    if (result.ok) { setNotice('원래 일정으로 복원했어요.'); onChanged(); setRefresh(n => n + 1) }
    else setError(result.message)
  }
  return <div><h3>일정 휴지통</h3><p>삭제한 내 일정은 30일 동안 복원할 수 있어요.</p>
    <button type="button" disabled={busy || loading} onClick={() => setRefresh(n => n + 1)}>새로고침</button>
    <p role="status">{loading ? '휴지통을 불러오는 중…' : notice}</p>{error && <p role="alert">{error}</p>}
    {data && (data.items.length ? <ul className="planner-trash-list">{data.items.map(item => <li key={item.id}>
      <div><strong>{item.title}</strong><small>{item.date}{item.endDate && item.endDate !== item.date ? ` ~ ${item.endDate}` : ''}</small>
      <small>{item.expiresAt.replace('T', ' ').slice(0, 16)} 만료 (한국 시간)</small></div>
      <button type="button" disabled={busy} aria-label={`${item.title} 복원`} onClick={() => void restore(item)}>복원</button>
    </li>)}</ul> : <p>휴지통이 비었어요.</p>)}
    {(page > 0 || data?.hasMore) && <nav aria-label="휴지통 목록 페이지"><button type="button" disabled={busy || loading || page === 0} onClick={() => setPage(page - 1)}>이전</button>
      <button type="button" disabled={busy || loading || !data?.hasMore} onClick={() => setPage(page + 1)}>다음</button></nav>}
  </div>
}
