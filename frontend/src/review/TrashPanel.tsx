// 이 파일 한눈에 보기: TrashPanel.tsx
// [화면에서 찾아보기]
// 현재 달력의 "일정 도구 → 휴지통"에서 30일 안에 삭제한 내 일정을 보여 줘요.
// 이 창은 CalendarTools 가 열어요. 삭제 직후 보이는 "실행취소"와 똑같은 복원 함수를 써요.
//
// [클릭해 보기]
// 예를 들어 41건 중 마지막 한 건을 복원하면 두 번째 장이 비어요. 새로 조회한 결과를 보고 첫 장으로 돌아가요.
// 화면은 TrashController 에 목록과 복원을 요청하고 실제로 기한이 남았는지는 TrashService 가 확인해요.

import { useEffect, useRef, useState } from 'react'
import { isAllDaySchedule } from '../allDay'
import { api } from '../api'
import { restoreSchedule } from './trashUndo'
import { tr } from '../i18n'

type Item = { allDay?: boolean; id: number; date: string; endDate: string | null; startTime: string; endTime: string | null; title: string; revision: number; expiresAt: string }
// items 는 여러 건의 배열([]), hasMore 는 다음 장이 있는지 알려 주는 참·거짓 값이에요.
type Page = { items: Item[]; hasMore: boolean }
// 다른 도구와 같은 입력 모양을 쓰지만 휴지통은 선택된 일정과 관계없어서 onChanged 만 사용해요.
function startLabel(item: Item) {
  return isAllDaySchedule(item) ? tr('종일') : item.startTime
}

export function TrashPanel({ onChanged }: { scheduleId: number | null; onChanged: () => void }) {
  // useState 의 첫 값은 현재 상태, 둘째는 바꿀 함수예요. 첫 페이지는 0번이고 refresh 는 같은 장을 다시 읽는 신호예요.
  const [page, setPage] = useState(0)
  const [refresh, setRefresh] = useState(0)
  // null 은 목록을 아직 안 받았다는 뜻이에요. 받아 온 목록이 비어 있는 것과 구별해요.
  const [data, setData] = useState<Page | null>(null)
  // busy 는 복원 중, loading 은 목록을 읽는 중이에요. 실패 안내와 성공 안내도 나눠 기억해요.
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  // useRef 는 다시 그리기를 기다리지 않고 바로 바꿀 수 있어요. 빠르게 두 번 누른 경우를 막는 데 써요.
  const restoring = useRef(false)
  // 장을 옮기거나 새로고침을 누른 순간에 이전 목록을 비우고 버튼을 잠가요.
  function loadPage(nextPage = page) {
    setData(null); setLoading(true); setError('')
    if (nextPage === page) setRefresh(n => n + 1)
    else setPage(nextPage)
  }

  // 페이지나 새로고침 번호가 바뀌면 useEffect 가 GET 으로 그 장을 요청해요.
  useEffect(() => {
    let current = true
    void api<Page>('GET', `/api/calendar/trash?page=${page}`).then(result => {
      // 먼저 보낸 요청이 뒤늦게 돌아와도 이미 다른 장을 읽는 중이면 건너뛰어요.
      if (!current) return
      // 첫 장이 아닌 곳에 남은 일정이 없으면 불러오는 상태를 유지하며 바로 앞 장을 읽어요.
      if (result.ok && result.data && page > 0 && !result.data.items.length) {
        setPage(page - 1)
        return
      }
      setLoading(false)
      if (result.ok && result.data) setData(result.data)
      else setError(result.message)
    })
    // 이전 작업을 정리할 때 current 를 끄면 그때 보낸 요청은 응답이 와도 현재 화면을 덮지 못해요.
    return () => { current = false }
  }, [page, refresh])

  // restore 는 목록 한 줄의 복원 단추에서 불러요. async 는 작업 중간에 서버 답을 기다릴 수 있는 함수예요.
  async function restore(item: Item) {
    if (restoring.current) return
    restoring.current = true; setBusy(true); setError(''); setNotice('')
    // await 로 답을 기다려요. 일정 번호와 목록에서 봤던 변경 번호를 같이 보내서 오래된 상태인지 확인해요.
    const result = await restoreSchedule(item.id, item.revision)
    restoring.current = false; setBusy(false)
    // 성공하면 바깥 달력에도 알려 주고 휴지통을 다시 읽어요. 실패하면 서버 설명을 표시해요.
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
