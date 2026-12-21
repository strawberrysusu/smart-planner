// 이 파일 한눈에 보기: InterviewPage.tsx
// ==========================================================================
// [면접 연습 화면에서 질문을 누르면]
// PlannerApp에서 면접 연습을 고르면 이 파일이 내 질문 목록을 읽어 와요. 예를 들어 7번 질문을
// 누르면 openId를 7로 바꾸고 그 질문 아래에 InterviewPractice를 그려요. 연습 시계와 답 저장은
// 그쪽에 있고, 여기는 어느 질문을 펼칠지, 목록에서 어떤 답과 횟수를 보여 줄지 관리해요.
//
// [저장한 답과 쓰던 초안을 구분해요]
// 저장한 답은 서버에서 받아요. 쓰던 글은 이 브라우저 탭에 맡길 수 있어요. 다른 탭에서 질문을
// 지우면 원래 칸에는 글을 보여 줄 수 없으니, 목록을 다시 받았을 때 남은 초안을 별도 상자로 옮겨요.
// 질문이 없어진 뒤에도 다음 질문으로 복사할 수 있게 하려는 거예요.
// ==========================================================================

import { useCallback, useContext, useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId, type ApiResult } from './api'
import { ANSWER_DRAFT, listDrafts, ORPHAN_DRAFT, removeDraft, saveDraft } from './drafts'
import { RecallContext, type Recall } from './plannerStorage'
import InterviewPractice from './InterviewPractice'
import { setLeaveGuard } from './leaveGuard'
import { letterLimit } from './letters'
import { findOrphans, mergeList, mergeQuestion, practiceSummary, readOrphan, type Orphan } from './practice'
import { newRequestId, pendingRequest, type PendingRequest } from './requestIds'
import type { InterviewData, InterviewQuestion } from './types'
import BackLink from './ui/components/BackLink'
import { confirmDialog } from './ui/confirmDialog'
import { offerUndoToast } from './undoToast'
import { tr, trPreset } from './i18n'

const emptyMarks: Recall = {}
const noStore = { read: () => emptyMarks, subscribe: () => () => {} }
const levels = ['못 외움', '헷갈림', '외움']

// 현재 회원이 탭에 맡겨 둔 '지워진 질문에 쓰던 글'을 읽어요.
function storedOrphans(meId: number | null): Orphan[] {
  if (meId === null) {
    return []
  }
  // map으로 저장된 글을 하나씩 읽고 filter로 모양이 맞지 않는 값(null)을 빼요.
  // orphan is Orphan은 남은 항목이 질문과 글이 있는 Orphan 형태라고 TypeScript에 알려 줘요.
  return listDrafts(ORPHAN_DRAFT, meId)
    .map(({ itemId, value }) => readOrphan(itemId, value))
    .filter((orphan): orphan is Orphan => orphan !== null)
}

// 부모인 PlannerApp이 이 창을 닫을 수 있도록 넘겨주는 함수가 onBack이에요.
type Props = {
  onBack: () => void
  backLabel?: string
  /** 설정 모달처럼 바깥 창이 제목과 뒤로 가기를 이미 그릴 때는 화면 머리를 숨겨요. */
  embedded?: boolean
}

// 면접 연습 (메뉴 > 면접 연습). AI 없이 혼자 연습하는 쉬운 판이다.
// 질문 목록에서 하나를 누르면 그 자리에 연습 칸(InterviewPractice)이 펼쳐진다: 시간을 재며 말해 보고, 답을 적어 둔다.
// 처음 쓰는 사람에게는 서버가 내 상황(취업 준비 중, 대학생 ...)의 기본 질문을 한 번 복사해 준다. 질문은 더하고 지울 수 있다
function InterviewPage({ onBack, backLabel = tr('돌아가기'), embedded = false }: Props) {
  // React의 useState는 현재 값과 바꾸는 함수를 돌려줘요. data가 null이면 목록을 아직 모르는
  // 상태예요. 목록은 받았지만 비어 있을 때는 질문을 추가하라는 안내가 떠요.
  const [data, setData] = useState<InterviewData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 펼친 질문 번호 (없으면 null)
  const [openId, setOpenId] = useState<number | null>(null)
  const [newQuestion, setNewQuestion] = useState('')
  // 질문을 더하거나 지우는 동안 true. 버튼을 막는다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  const pending = useRef<PendingRequest<{ question: string }> | null>(null)
  // 목록을 받아 오거나 바꾸는 요청마다 1 늘리는 번호. 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않게 한다
  // useRef가 가진 .current는 화면을 다시 그려도 남아요. 번호만 바꿔서는 다시 그리지 않으므로
  // 보여 줄 질문 번호는 useState, 늦게 온 응답을 구분할 번호는 useRef에 두어요.
  const latest = useRef(0)
  // 펼친 질문에 저장하지 않은 글이 있는지, 시간을 재고 있는지 (다른 질문을 펼치거나 메뉴로 돌아갈 때 물어본다)
  const dirty = useRef(false)
  const practicing = useRef(false)
  const leavePending = useRef<Promise<boolean> | null>(null)
  const [meId] = useState(getCurrentUserId)
  const store = useContext(RecallContext)
  const { subscribe, read } = store ?? noStore
  const marks = useSyncExternalStore(subscribe, read, read)
  const [filter, setFilter] = useState(0)
  const [recallError, setRecallError] = useState(false)
  const [orphans, setOrphans] = useState<Orphan[]>(() => storedOrphans(meId))
  const [orphanStatus, setOrphanStatus] = useState('')

  async function mark(id: number, level?: number) {
    if (!store || meId !== getCurrentUserId()) return false
    try {
      await store.mark(id, level)
      setRecallError(false)
      return true
    } catch {
      setRecallError(true)
      return false
    }
  }

  const reconcileQuestions = useCallback(
    (questions: InterviewQuestion[]) => {
      if (meId === null) {
        return
      }
      const ids = questions.map(q => q.id)
      if (meId === getCurrentUserId()) void store?.retain(ids).catch(() => setRecallError(true))
      const { gone, orphans: moved } = findOrphans(listDrafts(ANSWER_DRAFT, meId), ids)
      for (const orphan of moved) {
        // 옮긴 글마다 새 번호를 붙여요. 같은 질문에 쓰던 글이 두 개라도 같은 칸에 덮어쓰지 않게 해요.
        saveDraft(ORPHAN_DRAFT, meId, newRequestId(), orphan)
      }
      // 옮길 글을 저장한 뒤 원래 질문의 열쇠를 지워요. 브라우저 저장 공간이 부족해 기록에 실패하면
      // saveDraft가 성공 여부를 따로 주지 않으므로 여기서는 성공 여부를 확인할 수 없어요.
      for (const itemId of gone) {
        removeDraft(ANSWER_DRAFT, meId, itemId)
      }
      if (gone.length > 0) {
        setOrphans(storedOrphans(meId))
      }
    },
    [meId, store],
  )

  // 화면이 처음 뜰 때 내 질문을 받아 온다. 아직 기본 질문을 받기 전이면 받아 달라고 한다
  // useEffect는 화면에 나타난 뒤 할 일을 정해요. 먼저 GET으로 목록을 읽고, 준비가 아직
  // 되지 않은 경우에만 POST로 기본 질문 준비를 부탁해요. 질문이 0개인 경우와 첫 이용은 달라요.
  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
      let result: ApiResult<InterviewData> = await api<InterviewData>('GET', '/api/interview')
      if (!cancelled && result.ok && result.data !== null && !result.data.ready) {
        // 처음 쓰는 사람: 내 상황의 기본 질문을 복사해 달라고 한다 (탭 두 개가 같이 보내도 서버는 한 번만 복사한다)
        result = await api<InterviewData>('POST', '/api/interview/start')
      }
      // 다른 화면으로 떠났거나 뒤에 더 새로운 요청을 보냈다면 이 답은 쓰지 않아요.
      if (cancelled || mine !== latest.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
        reconcileQuestions(result.data.questions)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    // 화면을 닫을 때 cancelled를 true로 바꿔요. 이미 출발한 요청의 답이 나중에 올 수 있어요.
    return () => {
      cancelled = true
    }
  }, [reconcileQuestions])

  // 내 질문을 다시 받아 온다 (다른 탭에서 바뀐 것을 알았을 때). 받아 온 값을 돌려주고, 늦은 답이면 null.
  // 펼쳐 둔 질문이 없어졌으면(다른 탭에서 지움) 접는다. message 를 주면 목록 위에 보여 준다 (접히는 칸 안의 안내는 사라지므로)
  // message?: string에서 ?는 생략해도 되는 인자라는 뜻이에요.
  // 새 목록에서 질문이 사라지면 접힌 칸의 안내도 사라지므로 목록 위에 이유를 보여 줘요.
  const reload = useCallback(async (message?: string) => {
    if (message !== undefined) {
      setStatus('')
      setError(message)
    }
    const mine = ++latest.current
    const result = await api<InterviewData>('GET', '/api/interview')
    if (mine !== latest.current || !result.ok || result.data === null) {
      return null
    }
    const next = result.data
    // 목록 전부를 바꾸되, 그사이 받은 더 새 답·연습 기록은 남긴다 (practice.ts 의 mergeList)
    // prev는 가장 최근 목록이에요. ...next로 서버 답을 먼저 복사하고 질문만 새 기록과 합쳐요.
    // some은 조건을 만족하는 항목이 하나라도 있으면 true예요. 펼쳐 둔 번호가 남아야 열린 상태를 유지해요.
    setData((prev) => ({ ...next, questions: mergeList(prev?.questions, next.questions) }))
    setOpenId((id) => (id !== null && next.questions.some((q) => q.id === id) ? id : null))
    reconcileQuestions(next.questions)
    return next
  }, [reconcileQuestions])

  // 연습 칸이 서버에서 받은 질문 하나의 새 값을 목록에 넣는다 (더 새 값만 받아들인다. practice.ts 의 mergeQuestion)
  const updateQuestion = useCallback((updated: InterviewQuestion) => {
    // 답 저장 또는 연습 완료로 질문 하나만 받았을 때예요. map으로 같은 번호만 바꿔요.
    // 목록에 없는 질문이라면 늦게 도착한 응답 때문에 삭제한 질문을 되살리지 않아요.
    setData(
      (prev) =>
        prev && { ...prev, questions: prev.questions.map((q) => (q.id === updated.id ? mergeQuestion(q, updated) : q)) },
    )
  }, [])

  // 아래 두 함수는 펼친 연습 칸이 부모에게 '쓰는 중인지', '말하는 시간을 재는 중인지' 알리는 통로예요.
  const changeDirty = useCallback((value: boolean) => {
    dirty.current = value
  }, [])

  const changePracticing = useCallback((value: boolean) => {
    practicing.current = value
  }, [])

  // 펼친 질문을 떠나도 되는지 묻는다. 저장하지 않은 글이나 재고 있는 시간이 있으면 확인 창을 띄운다
  const canLeave = useCallback(() => {
    if (!practicing.current && !dirty.current) return true
    if (leavePending.current) return leavePending.current
    const check = (async () => {
      if (practicing.current) {
        const stop = await confirmDialog({
          message: tr('연습 시간을 재고 있어요. 멈추고 넘어갈까요? (이번 연습은 세지 않아요)'),
          confirmLabel: tr('확인'),
          cancelLabel: tr('취소'),
          danger: true,
        })
        if (!stop) return false
      }
      if (dirty.current) {
        const discard = await confirmDialog({
          message: tr('저장하지 않은 답이 있어요. 저장하지 않고 넘어갈까요?'),
          confirmLabel: tr('버리기'),
          cancelLabel: tr('취소'),
          danger: true,
        })
        if (!discard) return false
      }
      dirty.current = false
      practicing.current = false
      return true
    })()
    const tracked = check.then(
      (value) => {
        if (leavePending.current === tracked) leavePending.current = null
        return value
      },
      (error) => {
        if (leavePending.current === tracked) leavePending.current = null
        throw error
      },
    )
    leavePending.current = tracked
    return tracked
  }, [])

  // leaveGuard에 확인 함수를 등록해요. 현재 질문 전환과 화면 안의 돌아가기 버튼은 위 canLeave를 직접 불러요.
  // 브라우저의 뒤로·앞으로 가기에서는 usePlannerNavigation이 canLeavePage를 호출해요. 탭 닫기·새로고침은 별도로 아래에서 처리해요.
  useEffect(() => {
    setLeaveGuard(canLeave)
    // beforeunload는 새로고침이나 탭 닫기 직전에 브라우저가 알리는 이벤트예요.
    // dirty일 때만 기본 동작을 막아 확인을 요청해요. 실제 확인 창 표시는 브라우저 정책에 따라 달라요.
    function onBeforeUnload(event: BeforeUnloadEvent) {
      if (dirty.current) {
        event.preventDefault()
      }
    }
    window.addEventListener('beforeunload', onBeforeUnload)
    // 화면을 떠날 때 등록을 풀어야 다음 화면에서 이 질문 때문에 경고가 뜨지 않아요.
    return () => {
      setLeaveGuard(null)
      window.removeEventListener('beforeunload', onBeforeUnload)
    }
  }, [canLeave])

  async function toggle(id: number) {
    if (!(await canLeave())) {
      return
    }
    // 현재 번호와 누른 번호가 같으면 null로 접고 다르면 새 번호로 열어요. 조건 ? A : B라고 써요.
    setOpenId((current) => (current === id ? null : id))
    setError('')
    setStatus('')
  }

  function leavePage() {
    const result = canLeave()
    if (result === true) onBack()
    else if (typeof result !== 'boolean') void result.then((ok) => { if (ok) onBack() })
  }

  // 질문 더하기·지우기를 보내고, 성공하면 서버가 돌려준 내 질문 전부로 바꾼다. 성공하면 true
  async function change(method: 'POST' | 'DELETE', path: string, body: unknown, done: string) {
    // 목록을 바꾸는 동안 busy로 버튼을 잠가요. ++latest.current는 번호를 1 올리고
    // 그 값을 mine에 복사해, 기다리는 동안 더 새로운 요청이 왔는지 확인할 수 있게 해요.
    const mine = ++latest.current
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<InterviewData>(method, path, body)
    setBusy(false)
    if (mine !== latest.current) {
      return false
    }
    const next = result.data
    if (result.ok && next !== null) {
      // 추가·삭제로 받은 전체 목록에도 그사이 저장된 답과 새 연습 횟수를 반영해요.
      setData((prev) => ({ ...next, questions: mergeList(prev?.questions, next.questions) }))
      reconcileQuestions(next.questions)
      setStatus(done)
      return true
    }
    setError(result.message)
    // 404(이미 지워진 질문), 409(같은 질문, 50개)는 다른 탭에서 질문이 바뀌었을 수 있다. 목록을 새로 받아 온다
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      reload()
    }
    return false
  }

  // 새 질문 폼의 제출을 받아요. preventDefault로 페이지 이동을 막고 저장에 성공할 때만 칸을 비워요.
  async function addQuestion(event: { preventDefault: () => void }) {
    event.preventDefault()
    pending.current = pendingRequest(pending.current, { question: newQuestion })
    const ok = await change('POST', '/api/interview/questions', { question: newQuestion, requestId: pending.current.requestId }, tr('질문을 더했어요. 목록 맨 아래에 있어요.'))
    if (ok) {
      setFilter(0)
      pending.current = null
      setNewQuestion('')
    }
  }

  // 질문 하나를 지우면 그 질문의 답과 연습 기록도 없어지므로 대상 질문을 보여 주고 확인해요.
  async function removeQuestion(question: InterviewQuestion) {
    const confirmed = await confirmDialog({
      message: tr('이 질문을 지울까요?\n"{0}"\n적어 둔 답과 연습 기록도 같이 지워져요.', trPreset(question.question)),
      confirmLabel: tr('삭제'),
      cancelLabel: tr('취소'),
      danger: true,
    })
    if (!confirmed) {
      return
    }
    // 화면이 본 답의 판 번호를 같이 보낸다. 그사이 다른 탭에서 답이 저장됐으면 서버가 409 로 거절하고(아무것도 안 지움),
    // 목록을 다시 받아 새 답을 보여 준다. 사람이 새 답을 본 뒤에 다시 지울지 고른다 (Codex 3차 7번)
    const ok = await change(
      'DELETE',
      // 예를 들어 질문 7번의 답 3판을 보고 있었다면 주소 끝은 /7?revision=3이에요.
      `/api/interview/questions/${question.id}?revision=${question.answerRevision}`,
      undefined,
      tr('질문을 지웠어요.'),
    )
    if (ok) {
      dirty.current = false
      practicing.current = false
      setOpenId(null)
    }
  }

  // "지워진 질문에 쓰던 글"을 복사한다. 복사가 막힌 브라우저(http 주소 등)에서는 글 칸을 골라 두고 직접 복사하게 한다
  async function copyOrphan(orphan: Orphan, box: HTMLTextAreaElement | null) {
    try {
      // await로 클립보드에 적는 작업을 기다려요. 실패하면 catch 안에서 해당 글을 선택해 직접 복사하게 해요.
      await navigator.clipboard.writeText(orphan.text)
      setOrphanStatus(tr('복사했어요. 다른 질문의 답 칸에 붙여 넣을 수 있어요.'))
    } catch {
      box?.select()
      setOrphanStatus(tr('복사하지 못했어요. 글 칸을 길게 눌러(PC 는 Ctrl+C) 직접 복사해 주세요.'))
    }
  }

  // 버리기를 확인하면 이 탭의 보관 글만 지우고 목록을 다시 읽어요. 서버에 질문을 지우는 요청은 없어요.
  function dropOrphan(orphan: Orphan) {
    if (meId === null) {
      return
    }
    removeDraft(ORPHAN_DRAFT, meId, orphan.id)
    setOrphans(storedOrphans(meId))
    setOrphanStatus('')
    offerUndoToast({
      message: tr('저장하지 못한 글을 버렸어요.'),
      onUndo: () => {
        saveDraft(ORPHAN_DRAFT, meId, orphan.id, { question: orphan.question, text: orphan.text })
        setOrphans(storedOrphans(meId))
        return { ok: true, message: '' }
      },
      doneMessage: tr('저장하지 못한 글을 되살렸어요.'),
    })
  }

  const questions = data?.questions ?? []
  const count = questions.filter(q => marks[q.id] === 2).length
  const progress = tr('{0}개 중 {1}개 외움', questions.length, count)
  const matches = (id: number, mode = filter) => mode === 0 || (mode === 1 ? marks[id] !== 2 : marks[id] === 1)
  async function selectFilter(value: number) {
    if (value === filter) return
    if (openId !== null && !matches(openId, value)) {
      if (!await canLeave()) return
      setOpenId(null)
    }
    setFilter(value)
  }

  // 저장하지 않은 글이 탭에 맡겨져 있는 질문들 (목록에 "저장하지 않은 글 있음"으로 보여 준다)
  const draftIds = new Set(meId === null ? [] : listDrafts(ANSWER_DRAFT, meId).map((d) => d.itemId))

  // 아래 JSX에서 questions.map은 질문마다 한 줄을 만들고, q.id === openId인 줄만 연습 칸을 그려요.
  // index는 0부터 시작해 화면 순번에는 1을 더해요. key는 순번이 아닌 고유 번호를 써야
  // 앞쪽 질문을 지워도 다른 질문의 답이나 시계가 섞이지 않아요. onClick으로 누를 때 할 일을 정해요.
  return (
    <>
      {!embedded && (
        <div className="page-head">
          <div className="page-head-stack">
            <BackLink onClick={leavePage} label={backLabel} autoFocus />
            <h1>{tr('면접 연습')}</h1>
          </div>
        </div>
      )}
      <p className="sub">{tr('질문을 눌러 시간을 재며 소리 내어 답해 보세요. 답을 글로 적어 두면 다음에 다시 볼 수 있어요.')}</p>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">{tr('불러오는 중...')}</p>}

      {data !== null && (
        <div className="interview">
          <section className="panel" aria-labelledby="question-list-title">
            <h2 id="question-list-title">
              {tr('내 질문 ')}
              <span className="sub small">
                {data.questions.length} / {data.limit}
              </span>
            </h2>
            {(!store || recallError) && (
              <p role="alert" className="error sticky top-0 z-10 bg-[var(--surface)] py-2">{tr(store ? '암기 상태를 저장하지 못했어요. 이전 기록은 그대로예요.' : '암기 기록을 열 수 없어 체크를 사용할 수 없어요.')}</p>
            )}
            {store && questions.length > 0 && (
              <div className="grid gap-2">
                <span className="text-sm" aria-live="polite">{progress}</span>
                <progress className="w-full h-1.5 rounded-full overflow-hidden" aria-label={progress} value={count} max={questions.length} />
                <div className="recall-options">
                  {['전체', '못 외운 것만', '헷갈리는 것'].map((label, i) => (
                    <button key={label} type="button" aria-pressed={filter === i} onClick={() => void selectFilter(i)}>{tr(label)}</button>
                  ))}
                </div>
                {!questions.some(q => matches(q.id) || openId === q.id) && <p className="sub small">{tr('조건에 맞는 질문이 없어요.')}</p>}
              </div>
            )}
            {data.questions.length === 0 && <p className="sub small">{tr('질문이 없어요. 아래에서 더해 주세요.')}</p>}
            {error !== '' && (
              <p className="error" role="alert">
                {error}
              </p>
            )}
            <p className="status" role="status">
              {status}
            </p>
            {orphans.length > 0 && (
              <div className="unsaved-box orphan-box">
                <p className="small">
                  {tr('저장하지 못한 내 글이에요. 쓰던 질문이 다른 곳에서 지워졌어요. 필요하면 복사해서 다른 질문에 붙여 넣어 주세요.')}
                </p>
                {orphans.map((orphan) => (
                  <OrphanItem key={orphan.id} orphan={orphan} onCopy={copyOrphan} onDrop={dropOrphan} />
                ))}
                <p className="status" role="status">
                  {orphanStatus}
                </p>
              </div>
            )}
            <ul className="question-list">
              {questions.map((q, index) => {
                if (!matches(q.id) && openId !== q.id) return null
                const level = marks[q.id] ?? 0
                const check = store && (
                  <button type="button" className="recall-mark shrink-0 font-semibold" role="checkbox"
                    aria-checked={level === 1 ? 'mixed' : level === 2}
                    aria-label={tr('질문 {0} 암기 상태: {1}', index + 1, tr(levels[level]))}
                    onClick={() => void mark(q.id)}>
                    <span aria-hidden="true">{['', '−', '✓'][level]}</span>{tr(levels[level])}
                  </button>
                )
                return <li key={q.id} className={q.id === openId ? 'open' : 'flex items-center'}>
                  <button
                    type="button"
                    className="question-button"
                    aria-expanded={q.id === openId}
                    disabled={busy}
                    onClick={() => { void toggle(q.id) }}
                  >
                    <span className="question-text">
                      {index + 1}. {trPreset(q.question)}
                    </span>
                    <span className="sub small">
                      {practiceSummary(q.practiceCount, q.lastPracticedOn)}
                      {q.answer !== '' ? tr(' · 답 적어 둠') : ''}
                      {q.id !== openId && draftIds.has(String(q.id)) ? tr(' · 저장하지 않은 글 있음') : ''}
                    </span>
                  </button>
                  {q.id !== openId && check}
                  {q.id === openId && (
                    <InterviewPractice
                      key={q.id}
                      question={q}
                      recallCheck={check}
                      onRate={store ? level => mark(q.id, level) : undefined}
                      answerMax={data.answerMax}
                      locked={busy}
                      onUpdated={updateQuestion}
                      onReload={reload}
                      onDirtyChange={changeDirty}
                      onPracticingChange={changePracticing}
                      onDelete={() => { void removeQuestion(q) }}
                    />
                  )}
                </li>
              })}
            </ul>
          </section>

          <section className="panel" aria-labelledby="question-new-title">
            <h2 id="question-new-title">{tr('질문 더하기')}</h2>
            {data.questions.length >= data.limit ? (
              <p className="sub small">{tr('질문은 {0}개까지 만들 수 있어요. 더하려면 하나를 지워 주세요.', data.limit)}</p>
            ) : (
              <form className="question-new" onSubmit={addQuestion} noValidate>
                <label>
                  {tr('새 질문 ({0}자 이하)', data.questionMax)}
                  <input
                    type="text"
                    value={newQuestion}
                    placeholder={tr('예: 우리 회사를 어떻게 알게 되었나요?')}
                    disabled={busy}
                    {...letterLimit(newQuestion, data.questionMax, setNewQuestion)}
                  />
                </label>
                <button type="submit" className="btn-primary" disabled={busy}>
                  {tr('질문 더하기')}
                </button>
              </form>
            )}
          </section>
        </div>
      )}
    </>
  )
}

// "지워진 질문에 쓰던 글" 하나: 어느 질문이었는지, 글(읽기만), 복사·버리기
function OrphanItem({
  orphan,
  onCopy,
  onDrop,
}: {
  orphan: Orphan
  onCopy: (orphan: Orphan, box: HTMLTextAreaElement | null) => void
  onDrop: (orphan: Orphan) => void
}) {
  // ref로 글이 보이는 실제 칸을 기억해요. 복사 버튼을 누르면 이 칸까지 전달하므로
  // 자동 복사가 실패해도 해당 글만 선택할 수 있어요.
  const box = useRef<HTMLTextAreaElement>(null)
  return (
    <div className="orphan">
      <p className="sub small">{tr('지워진 질문: {0}', trPreset(orphan.question))}</p>
      <textarea ref={box} value={orphan.text} rows={4} readOnly aria-label={tr('저장하지 못한 내 글 ({0})', trPreset(orphan.question))} />
      <div className="button-row">
        <button type="button" className="btn-secondary" onClick={() => onCopy(orphan, box.current)}>
          {tr('복사')}
        </button>
        <button type="button" className="text-button" onClick={() => onDrop(orphan)}>
          {tr('버리기')}
        </button>
      </div>
    </div>
  )
}

export default InterviewPage
