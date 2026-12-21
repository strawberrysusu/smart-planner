import { useEffect, useRef, useState } from 'react'
import { isAllDaySchedule } from '../allDay'
import { api } from '../api'
import { restoreSchedule } from './trashUndo'
import { tr } from '../i18n'

type Item = { allDay?: boolean; id: number; date: string; endDate: string | null; startTime: string; endTime: string | null; title: string; revision: number; expiresAt: string }
type Page = { items: Item[]; hasMore: boolean }
function startLabel(item: Item) {
  return isAllDaySchedule(item) ? tr('종일') : item.startTime
}

export function TrashPanel({ onChanged }: { scheduleId: number | null; onChanged: () => void }) {
  const [page, setPage] = useState(0)
  const [refresh, setRefresh] = useState(0)
  const [data, setData] = useState<Page | null>(null)
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const restoring = useRef(false)
  function loadPage(nextPage = page) {
    setData(null); setLoading(true); setError('')
    if (nextPage === page) setRefresh(n => n + 1)
    else setPage(nextPage)
  }

  useEffect(() => {
    let current = true
    void api<Page>('GET', `/api/calendar/trash?page=${page}`).then(result => {
      if (!current) return
      if (result.ok && result.data && page > 0 && !result.data.items.length) {
        setPage(page - 1)
        return
      }
      setLoading(false)
      if (result.ok && result.data) setData(result.data)
      else setError(result.message)
    })
    return () => { current = false }
  }, [page, refresh])

  async function restore(item: Item) {
    if (restoring.current) return
    restoring.current = true; setBusy(true); setError(''); setNotice('')
    const result = await restoreSchedule(item.id, item.revision)
    restoring.current = false; setBusy(false)
    if (result.ok) { setNotice(tr('원래 일정으로 복원했어요.')); onChanged(); loadPage() }
    else setError(result.message)
  }
  return <section className="tools-panel">
    <h3 className="tools-title">{tr('일정 휴지통')}</h3>
    <p className="tools-hint">{tr('삭제한 내 일정은 30일 동안 복원할 수 있어요.')}</p>
    <div className="tools-actions"><button type="button" className="tools-secondary" disabled={busy || loading} onClick={() => loadPage()}>{tr('새로고침')}</button></div>
    <p role="status" className="tools-status">{loading ? tr('휴지통을 불러오는 중…') : notice}</p>{error && <p role="alert">{error}</p>}
    {data && (data.items.length ? <ul className="planner-trash-list">{data.items.map(item => <li key={item.id}>
      <div className="planner-trash-row"><strong>{item.title}</strong><small>{item.date}{item.endDate && item.endDate !== item.date ? ` ~ ${item.endDate}` : ''} · {startLabel(item)}</small>
      <small>{tr('{0} 만료 (한국 시간)', item.expiresAt.replace('T', ' ').slice(0, 16))}</small></div>
      <button type="button" className="tools-secondary" disabled={busy} aria-label={tr('{0} 복원', [item.title, item.date, startLabel(item), '#' + item.id].join(' · '))} onClick={() => void restore(item)}>{tr('복원')}</button>
    </li>)}</ul> : <p className="tools-empty">{tr('휴지통이 비었어요.')}</p>)}
    {(page > 0 || data?.hasMore) && <nav className="tools-pager" aria-label={tr('휴지통 목록 페이지')}><button type="button" className="tools-secondary" disabled={busy || loading || page === 0} onClick={() => loadPage(page - 1)}>{tr('이전')}</button>
      <button type="button" className="tools-secondary" disabled={busy || loading || !data?.hasMore} onClick={() => loadPage(page + 1)}>{tr('다음')}</button></nav>}
  </section>
}
