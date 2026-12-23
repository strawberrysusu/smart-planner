import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId } from './api'
import { ANSWER_DRAFT, loadDraft, removeDraft, saveDraft } from './drafts'
import { countLetters, letterLimit } from './letters'
import { clockText, durationText, PRACTICE_SECONDS, restoreAnswerDraft, secondsLeft } from './practice'
import type { InterviewData, InterviewQuestion } from './types'
import { useSettingsPreferences } from './settingsPreferences'
import { tr } from './i18n'

type Props = {
  question: InterviewQuestion
  answerMax: number
  locked: boolean
  onUpdated: (question: InterviewQuestion) => void
  onReload: (message?: string) => Promise<InterviewData | null>
  onDirtyChange: (dirty: boolean) => void
  onPracticingChange: (practicing: boolean) => void
  recallCheck: ReactNode
  onRate?: (level: number) => Promise<boolean>
  onDelete: () => void
}

function InterviewPractice({
  question,
  answerMax,
  locked,
  onUpdated,
  onReload,
  onDirtyChange,
  onPracticingChange,
  recallCheck,
  onRate,
  onDelete,
}: Props) {
  const { preferences: { showPracticeScript }, update } = useSettingsPreferences()
  const timer = useRef<HTMLElement>(null)
  useEffect(() => {
    if (!showPracticeScript || !timer.current) return
    const item = timer.current.closest('li')
    if (item && item.getBoundingClientRect().top < 0) item.scrollIntoView({ block: 'start' })
    timer.current.scrollIntoView({ block: 'nearest' })
  }, [showPracticeScript])

  const questionId = question.id
  const [meId] = useState(getCurrentUserId)
  const [restored] = useState(() =>
    restoreAnswerDraft(meId === null ? null : loadDraft(ANSWER_DRAFT, meId, questionId), question),
  )

  const [seconds, setSeconds] = useState(60)
  const [startedAt, setStartedAt] = useState<number | null>(null)
  const [now, setNow] = useState(0)
  const [rate, setRate] = useState(false)
  const [recording, setRecording] = useState(false)
  const [practiceError, setPracticeError] = useState('')
  const [practiceStatus, setPracticeStatus] = useState('')

  const [draft, setDraft] = useState(restored.text)
  const [base, setBase] = useState({ answer: question.answer, revision: question.answerRevision })
  const [unsaved, setUnsaved] = useState<string | null>(restored.unsaved)
  const [saving, setSaving] = useState(false)
  const [answerError, setAnswerError] = useState('')
  const [answerStatus, setAnswerStatus] = useState(
    restored.restored === 'same'
      ? tr('저장하지 않고 두었던 글을 다시 불러왔어요. 확인한 뒤 "답 저장"을 눌러 주세요.')
      : restored.restored === 'changed'
        ? tr('쓰다 둔 글을 다시 불러왔어요. 그사이 다른 곳에서 답이 저장되어서 아래 상자에 넣어 두었어요.')
        : '',
  )
  const alive = useRef(true)

  const running = startedAt !== null
  const left = running ? secondsLeft(startedAt, seconds, now) : seconds

  const record = useCallback(
    async (prefix: string) => {
      setRate(true)
      setRecording(true)
      setPracticeError('')
      const result = await api<InterviewQuestion>('POST', `/api/interview/questions/${questionId}/practice`)
      setRecording(false)
      const saved = result.data
      if (result.ok && saved !== null) {
        onUpdated(saved)
        setPracticeStatus(tr('{0}연습을 적어 두었어요. 이 질문은 지금까지 {1}번 연습했어요.', prefix, saved.practiceCount))
        return
      }
      setPracticeError(result.message)
      if (result.status === 404 && result.code !== ACCOUNT_CHANGED) {
        onReload(result.message)
      }
    },
    [questionId, onUpdated, onReload],
  )

  useEffect(() => {
    if (startedAt === null) {
      return
    }
    const id = window.setInterval(() => {
      const current = Date.now()
      setNow(current)
      if (secondsLeft(startedAt, seconds, current) === 0) {
        window.clearInterval(id)
        setStartedAt(null)
        onPracticingChange(false)
        record(tr('시간이 다 됐어요. '))
      }
    }, 250)
    return () => {
      window.clearInterval(id)
    }
  }, [startedAt, seconds, record, onPracticingChange])

  useEffect(() => {
    alive.current = true
    return () => {
      alive.current = false
      onDirtyChange(false)
      onPracticingChange(false)
    }
  }, [onDirtyChange, onPracticingChange])

  const questionText = question.question
  useEffect(() => {
    if (meId !== null) {
      if (draft === base.answer && unsaved === null) {
        removeDraft(ANSWER_DRAFT, meId, questionId)
      } else {
        saveDraft(ANSWER_DRAFT, meId, questionId, {
          text: draft,
          revision: base.revision,
          question: questionText,
          unsaved,
          edited: draft !== base.answer,
        })
      }
    }
    onDirtyChange(draft !== base.answer || unsaved !== null)
  }, [meId, questionId, questionText, draft, base, unsaved, onDirtyChange])

  const [knownRevision, setKnownRevision] = useState(question.answerRevision)
  if (question.answerRevision !== knownRevision) {
    setKnownRevision(question.answerRevision)
    if (question.answerRevision > base.revision && !saving) {
      const typed = draft !== base.answer && draft !== question.answer
      const kept = typed ? (unsaved === null ? draft : `${unsaved}\n\n${draft}`) : unsaved
      setBase({ answer: question.answer, revision: question.answerRevision })
      setDraft(question.answer)
      setUnsaved(kept)
      setAnswerStatus(
        typed
          ? tr('다른 곳에서 저장한 최신 답을 불러왔어요. 쓰던 글은 아래 상자에 남겨 두었어요.')
          : tr('다른 곳에서 저장한 최신 답을 불러왔어요.'),
      )
    }
  }

  function start() {
    const time = Date.now()
    setRate(false)
    setStartedAt(time)
    setNow(time)
    setPracticeError('')
    setPracticeStatus('')
    onPracticingChange(true)
  }

  function finish() {
    setStartedAt(null)
    onPracticingChange(false)
    record('')
  }

  function cancel() {
    setStartedAt(null)
    onPracticingChange(false)
    setPracticeStatus(tr('연습을 멈췄어요. 이번 연습은 세지 않아요.'))
  }

  function changeDraft(text: string) {
    setDraft(text)
    setAnswerStatus('')
  }

  async function saveAnswer(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (countLetters(draft) > answerMax) {
      setAnswerError(tr('답은 {0}자까지 쓸 수 있어요.', answerMax))
      return
    }
    const sent = draft
    setSaving(true)
    setAnswerError('')
    setAnswerStatus('')
    const result = await api<InterviewQuestion>('PUT', `/api/interview/questions/${questionId}/answer`, {
      answer: sent,
      revision: base.revision,
    })
    const saved = result.data
    if (result.ok && saved !== null) {
      onUpdated(saved)
      if (!alive.current) {
        if (meId !== null) {
          // 저장을 기다리다 '버리기'로 나갔으면 남은 글을 다시 만들지 않는다.
          if (unsaved === null || loadDraft(ANSWER_DRAFT, meId, questionId) === null) {
            removeDraft(ANSWER_DRAFT, meId, questionId)
          } else {
            saveDraft(ANSWER_DRAFT, meId, questionId, {
              text: saved.answer,
              revision: saved.answerRevision,
              question: question.question,
              unsaved,
              edited: false,
            })
          }
        }
        return
      }
      setBase({ answer: saved.answer, revision: saved.answerRevision })
      setDraft(saved.answer)
      setAnswerStatus(saved.answer === '' ? tr('답을 지웠어요.') : tr('답을 저장했어요.'))
    } else if (!alive.current) {
      return
    } else {
      setAnswerError(result.message)
      if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
        const fresh = await onReload()
        const latest = fresh?.questions.find((q) => q.id === questionId)
        if (latest !== undefined && alive.current) {
          setUnsaved(sent)
          setDraft(latest.answer)
          setBase({ answer: latest.answer, revision: latest.answerRevision })
        }
      } else if (result.status === 404 && result.code !== ACCOUNT_CHANGED) {
        onReload(result.message)
      }
    }
    setSaving(false)
  }

  function restoreUnsaved() {
    if (unsaved === null) {
      return
    }
    setDraft(unsaved)
    setUnsaved(null)
    setAnswerError('')
  }

  function dropUnsaved() {
    setUnsaved(null)
  }

  const letters = countLetters(draft)
  const tooLong = letters > answerMax
  const busy = locked || saving || recording

  return (
    <div className="practice">
      <div className="flex items-center justify-between gap-2 flex-wrap">
        <button
          type="button"
          className="script-toggle flex items-center gap-2 self-start min-h-11 rounded-lg"
          aria-pressed={showPracticeScript}
          onClick={() => update('showPracticeScript', !showPracticeScript)}
        >
          {tr('대본 보기')}
        </button>
        {recallCheck}
      </div>
      {showPracticeScript && (
        <div className="notice-box practice-script" role="region" aria-label={tr('대본 보기')} tabIndex={0}>
          {question.answer || tr('저장된 답변이 없어요')}
        </div>
      )}
      <section ref={timer} className="practice-timer" aria-label={tr('시간 재며 연습하기')}>
        <p hidden={running} className="sub small">{tr('시간을 정하고 소리 내어 답해 보세요. 다 말했거나 시간이 끝나면 연습 한 번으로 적어 둬요.')}</p>
        <div className="segmented three" role="radiogroup" aria-label={tr('연습 시간')}>
          {PRACTICE_SECONDS.map((choice) => (
            <label key={choice} className={choice === seconds ? 'segment on' : 'segment'}>
              <input
                type="radio"
                name={`practice-seconds-${questionId}`}
                value={choice}
                checked={choice === seconds}
                disabled={running || busy}
                onChange={() => setSeconds(choice)}
              />
              {durationText(choice)}
            </label>
          ))}
        </div>
        <p className={running && left <= 10 ? 'clock soon' : 'clock'} aria-hidden="true">
          {clockText(left)}
        </p>
        <div className="button-row">
          {running ? (
            <>
              <button type="button" className="btn-primary" onClick={finish}>
                {tr('다 말했어요')}
              </button>
              <button type="button" className="btn-secondary" onClick={cancel}>
                {tr('그만두기')}
              </button>
            </>
          ) : (
            <button type="button" className="btn-primary" disabled={busy} onClick={start}>
              {tr('연습 시작 ({0})', durationText(seconds))}
            </button>
          )}
        </div>
        {rate && onRate && (
          <div className="recall-options" role="group" aria-label={tr('이번엔 어땠나요?')}>
            <span className="basis-full sm:basis-auto">{tr('이번엔 어땠나요?')}</span>
            {['외웠어요', '헷갈려요', '아직이에요'].map((text, i) => (
              <button type="button" key={text} onClick={async () => { if (await onRate(2 - i)) setRate(false) }}>{tr(text)}</button>
            ))}
            <button type="button" onClick={() => setRate(false)}>{tr('건너뛰기')}</button>
          </div>
        )}
        {practiceError !== '' && (
          <p className="error" role="alert">
            {practiceError}
          </p>
        )}
        <p className="status" role="status">
          {practiceStatus}
        </p>
      </section>

      <form className="answer-form" onSubmit={saveAnswer} noValidate hidden={running}>
        <label>
          {tr('내 답 (적어 두면 다음에 다시 볼 수 있어요)')}
          <textarea value={draft} rows={8} disabled={saving} {...letterLimit(draft, answerMax, changeDraft)} />
        </label>
        <p className={tooLong ? 'counter over' : 'counter'}>
          {tr('{0} / {1}자', letters, answerMax)}
        </p>
        {draft !== base.answer && !saving && <p className="sub small">{tr('아직 저장하지 않은 글이 있어요.')}</p>}

        {unsaved !== null && (
          <div className="unsaved-box">
            <p className="small">
              {tr('저장하지 못한 내 글이에요. 다른 곳에서 저장한 최신 답을 위 칸에 불러왔어요. 내 글이 맞다면 "답 칸에 다시 넣기"를 누른 뒤 저장해 주세요.')}
            </p>
            <textarea value={unsaved} rows={4} readOnly aria-label={tr('저장하지 못한 내 글')} />
            <div className="button-row">
              <button type="button" className="btn-secondary" disabled={saving} onClick={restoreUnsaved}>
                {tr('답 칸에 다시 넣기')}
              </button>
              <button type="button" className="text-button" disabled={saving} onClick={dropUnsaved}>
                {tr('버리기')}
              </button>
            </div>
          </div>
        )}

        {answerError !== '' && (
          <p className="error" role="alert">
            {answerError}
          </p>
        )}
        <p className="status" role="status">
          {answerStatus}
        </p>
        <div className="button-row">
          <button type="submit" className="btn-primary" disabled={busy || draft === base.answer || tooLong}>
            {tr('답 저장')}
          </button>
          <button type="button" className="text-button danger" disabled={busy} onClick={onDelete}>
            {tr('이 질문 지우기')}
          </button>
        </div>
      </form>
    </div>
  )
}

export default InterviewPractice
