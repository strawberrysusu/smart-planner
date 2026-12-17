import { useCallback, useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId, type ApiResult } from './api'
import { ANSWER_DRAFT, listDrafts, ORPHAN_DRAFT, removeDraft, saveDraft } from './drafts'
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

function storedOrphans(meId: number | null): Orphan[] {
  if (meId === null) {
    return []
  }
  return listDrafts(ORPHAN_DRAFT, meId)
    .map(({ itemId, value }) => readOrphan(itemId, value))
    .filter((orphan): orphan is Orphan => orphan !== null)
}

type Props = {
  onBack: () => void
  backLabel?: string
  embedded?: boolean
}

function InterviewPage({ onBack, backLabel = tr('돌아가기'), embedded = false }: Props) {
  const [data, setData] = useState<InterviewData | null>(null)
  const [loadError, setLoadError] = useState('')
  const [openId, setOpenId] = useState<number | null>(null)
  const [newQuestion, setNewQuestion] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  const pending = useRef<PendingRequest<{ question: string }> | null>(null)
  const latest = useRef(0)
  const dirty = useRef(false)
  const practicing = useRef(false)
  const leavePending = useRef<Promise<boolean> | null>(null)
  const [meId] = useState(getCurrentUserId)
  const [orphans, setOrphans] = useState<Orphan[]>(() => storedOrphans(meId))
  const [orphanStatus, setOrphanStatus] = useState('')

  const keepOrphans = useCallback(
    (questions: InterviewQuestion[]) => {
      if (meId === null) {
        return
      }
      const { gone, orphans: moved } = findOrphans(
        listDrafts(ANSWER_DRAFT, meId),
        questions.map((q) => q.id),
      )
      for (const orphan of moved) {
        saveDraft(ORPHAN_DRAFT, meId, newRequestId(), orphan)
      }
      for (const itemId of gone) {
        removeDraft(ANSWER_DRAFT, meId, itemId)
      }
      if (gone.length > 0) {
        setOrphans(storedOrphans(meId))
      }
    },
    [meId],
  )

  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
      let result: ApiResult<InterviewData> = await api<InterviewData>('GET', '/api/interview')
      if (!cancelled && result.ok && result.data !== null && !result.data.ready) {
        result = await api<InterviewData>('POST', '/api/interview/start')
      }
      if (cancelled || mine !== latest.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
        keepOrphans(result.data.questions)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [keepOrphans])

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
    setData((prev) => ({ ...next, questions: mergeList(prev?.questions, next.questions) }))
    setOpenId((id) => (id !== null && next.questions.some((q) => q.id === id) ? id : null))
    keepOrphans(next.questions)
    return next
  }, [keepOrphans])

  const updateQuestion = useCallback((updated: InterviewQuestion) => {
    setData(
      (prev) =>
        prev && { ...prev, questions: prev.questions.map((q) => (q.id === updated.id ? mergeQuestion(q, updated) : q)) },
    )
  }, [])

  const changeDirty = useCallback((value: boolean) => {
    dirty.current = value
  }, [])

  const changePracticing = useCallback((value: boolean) => {
    practicing.current = value
  }, [])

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

  useEffect(() => {
    setLeaveGuard(canLeave)
    function onBeforeUnload(event: BeforeUnloadEvent) {
      if (dirty.current) {
        event.preventDefault()
      }
    }
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => {
      setLeaveGuard(null)
      window.removeEventListener('beforeunload', onBeforeUnload)
    }
  }, [canLeave])

  async function toggle(id: number) {
    if (!(await canLeave())) {
      return
    }
    setOpenId((current) => (current === id ? null : id))
    setError('')
    setStatus('')
  }

  function leavePage() {
    const result = canLeave()
    if (result === true) onBack()
    else if (typeof result !== 'boolean') void result.then((ok) => { if (ok) onBack() })
  }

  async function change(method: 'POST' | 'DELETE', path: string, body: unknown, done: string) {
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
      setData((prev) => ({ ...next, questions: mergeList(prev?.questions, next.questions) }))
      keepOrphans(next.questions)
      setStatus(done)
      return true
    }
    setError(result.message)
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      reload()
    }
    return false
  }

  async function addQuestion(event: { preventDefault: () => void }) {
    event.preventDefault()
    pending.current = pendingRequest(pending.current, { question: newQuestion })
    const ok = await change('POST', '/api/interview/questions', { question: newQuestion, requestId: pending.current.requestId }, tr('질문을 더했어요. 목록 맨 아래에 있어요.'))
    if (ok) {
      pending.current = null
      setNewQuestion('')
    }
  }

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
    const ok = await change(
      'DELETE',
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

  async function copyOrphan(orphan: Orphan, box: HTMLTextAreaElement | null) {
    try {
      await navigator.clipboard.writeText(orphan.text)
      setOrphanStatus(tr('복사했어요. 다른 질문의 답 칸에 붙여 넣을 수 있어요.'))
    } catch {
      box?.select()
      setOrphanStatus(tr('복사하지 못했어요. 글 칸을 길게 눌러(PC 는 Ctrl+C) 직접 복사해 주세요.'))
    }
  }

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

  const draftIds = new Set(meId === null ? [] : listDrafts(ANSWER_DRAFT, meId).map((d) => d.itemId))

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
              {data.questions.map((q, index) => (
                <li key={q.id} className={q.id === openId ? 'open' : undefined}>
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
                  {q.id === openId && (
                    <InterviewPractice
                      key={q.id}
                      question={q}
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
              ))}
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

function OrphanItem({
  orphan,
  onCopy,
  onDrop,
}: {
  orphan: Orphan
  onCopy: (orphan: Orphan, box: HTMLTextAreaElement | null) => void
  onDrop: (orphan: Orphan) => void
}) {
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
