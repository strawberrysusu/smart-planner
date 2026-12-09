import { useCallback, useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId } from './api'
import { ANSWER_DRAFT, loadDraft, removeDraft, saveDraft } from './drafts'
import { countLetters, letterLimit } from './letters'
import { clockText, durationText, PRACTICE_SECONDS, restoreAnswerDraft, secondsLeft } from './practice'
import type { InterviewData, InterviewQuestion } from './types'

type Props = {
  question: InterviewQuestion
  answerMax: number // 답 최대 글자 수
  locked: boolean // 목록을 바꾸는 중(질문 지우기 등)이면 true. 버튼을 막는다
  onUpdated: (question: InterviewQuestion) => void // 서버가 돌려준 이 질문의 새 값을 목록에 알린다
  onReload: (message?: string) => Promise<InterviewData | null> // 내 질문을 다시 받아 온다 (message 는 목록 위에 보여 줄 안내)
  onDirtyChange: (dirty: boolean) => void // 저장하지 않은 글이 생기거나 없어지면 알린다
  onPracticingChange: (practicing: boolean) => void // 시간 재기가 시작되거나 끝나면 알린다
  onDelete: () => void // "이 질문 지우기"
}

// 면접 질문 하나를 펼친 칸: 시간을 재며 연습하기(위)와 답 적어 두기(아래).
// 질문마다 따로 만들어진다 (InterviewPage 가 key 로 질문 번호를 준다). 다른 질문을 펼치면 이 칸은 사라지고, 재던 시간도 멈춘다
function InterviewPractice({
  question,
  answerMax,
  locked,
  onUpdated,
  onReload,
  onDirtyChange,
  onPracticingChange,
  onDelete,
}: Props) {
  const questionId = question.id
  // 이 화면의 회원 번호. 쓰던 글을 이 회원 이름으로 탭에 맡겨 둔다 (다른 계정 화면은 읽지 않는다)
  const [meId] = useState(getCurrentUserId)
  // 이 칸을 열 때, 탭에 맡겨 둔 쓰던 글이 있으면 되살린다 (로그인이 풀려 다시 로그인했거나, 새로고침했거나, 다른 메뉴에 다녀온 경우)
  const [restored] = useState(() =>
    restoreAnswerDraft(meId === null ? null : loadDraft(ANSWER_DRAFT, meId, questionId), question),
  )

  // 시간 재기. startedAt = 시작한 때(밀리초, 재지 않을 때는 null), now = 마지막으로 확인한 지금
  const [seconds, setSeconds] = useState(90)
  const [startedAt, setStartedAt] = useState<number | null>(null)
  const [now, setNow] = useState(0)
  const [recording, setRecording] = useState(false)
  const [practiceError, setPracticeError] = useState('')
  const [practiceStatus, setPracticeStatus] = useState('')

  // 답 칸. base = 서버에서 받은 답과 그 저장 번호 (저장할 때 이 번호를 보낸다)
  const [draft, setDraft] = useState(restored.text)
  const [base, setBase] = useState({ answer: question.answer, revision: question.answerRevision })
  // 다른 탭이 먼저 답을 저장해서 내 글을 저장하지 못했을 때, 그 글을 여기에 남겨 둔다
  const [unsaved, setUnsaved] = useState<string | null>(restored.unsaved)
  const [saving, setSaving] = useState(false)
  const [answerError, setAnswerError] = useState('')
  const [answerStatus, setAnswerStatus] = useState(
    restored.restored === 'same'
      ? '저장하지 않고 두었던 글을 다시 불러왔어요. 확인한 뒤 "답 저장"을 눌러 주세요.'
      : restored.restored === 'changed'
        ? '쓰다 둔 글을 다시 불러왔어요. 그사이 다른 곳에서 답이 저장되어서 아래 상자에 넣어 두었어요.'
        : '',
  )
  // 이 칸이 아직 화면에 있는지. 저장 답이 늦게 와서 그사이 칸이 닫혔으면(다른 질문을 펼침),
  // 이 칸의 "저장하지 않은 글" 표시를 바꾸지 않는다 (지금 펼친 다른 질문의 표시를 잘못 바꾸지 않게)
  const alive = useRef(true)

  const running = startedAt !== null
  const left = running ? secondsLeft(startedAt, seconds, now) : seconds

  // 연습 한 번을 서버에 적는다 (횟수 + 1, 마지막 연습 날). prefix = 안내 앞에 붙일 말
  const record = useCallback(
    async (prefix: string) => {
      setRecording(true)
      setPracticeError('')
      const result = await api<InterviewQuestion>('POST', `/api/interview/questions/${questionId}/practice`)
      setRecording(false)
      const saved = result.data
      if (result.ok && saved !== null) {
        onUpdated(saved)
        setPracticeStatus(`${prefix}연습을 적어 두었어요. 이 질문은 지금까지 ${saved.practiceCount}번 연습했어요.`)
        return
      }
      setPracticeError(result.message)
      // 404 = 다른 탭에서 이 질문을 지웠다. 목록을 다시 받아 온다 (이 칸은 닫히므로 안내는 목록 위에 보인다)
      if (result.status === 404 && result.code !== ACCOUNT_CHANGED) {
        onReload(result.message)
      }
    },
    [questionId, onUpdated, onReload],
  )

  // 시간을 재는 동안 0.25초마다 남은 시간을 다시 계산한다. 0 이 되면 멈추고 연습 한 번을 적는다.
  // 이 칸이 사라지면(다른 질문을 펼치거나 다른 메뉴로 감) return 의 clearInterval 로 멈추고, 그 연습은 세지 않는다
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
        record('시간이 다 됐어요. ')
      }
    }, 250)
    return () => {
      window.clearInterval(id)
    }
  }, [startedAt, seconds, record, onPracticingChange])

  // 이 칸이 사라질 때(질문을 접거나, 다른 탭에서 지워져 목록에서 빠질 때) "저장하지 않은 글", "재는 중" 표시를 내려 둔다.
  // 그래야 사라진 칸 때문에 다른 질문을 펼칠 때 쓸데없는 확인 창이 뜨지 않는다
  useEffect(() => {
    alive.current = true
    return () => {
      alive.current = false
      onDirtyChange(false)
      onPracticingChange(false)
    }
  }, [onDirtyChange, onPracticingChange])

  // 답 칸과 상자의 글이 바뀔 때마다: 쓰던 글을 탭에 맡겨 두거나(저장하지 않은 글이 있을 때) 지우고(저장한 답과 같아졌을 때),
  // "저장하지 않은 글이 있음"을 목록에 알린다 (다른 질문을 펼치거나 떠날 때 물어보게).
  // 로그인이 풀려도, 새로고침해도 같은 계정으로 이 질문을 다시 열면 되살아난다. 다른 계정 화면은 읽지 않는다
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

  // 목록에서 이 질문의 더 새 답을 받았을 때 (다른 탭에서 저장한 답을 "다시 받기"로 알게 됨, 지우기가 409 를 받은 뒤 등):
  // 답 칸을 그 답으로 맞추고, 쓰던 글이 있었으면 버리지 않고 "저장하지 못한 내 글" 상자로 옮긴다.
  // 사람이 새 답을 본 뒤에 다시 고르게 한다 (Codex 3차 7번). 저장하는 중이면 저장의 답이 맞춘다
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
          ? '다른 곳에서 저장한 최신 답을 불러왔어요. 쓰던 글은 아래 상자에 남겨 두었어요.'
          : '다른 곳에서 저장한 최신 답을 불러왔어요.',
      )
    }
  }

  function start() {
    const time = Date.now()
    setStartedAt(time)
    setNow(time)
    setPracticeError('')
    setPracticeStatus('')
    onPracticingChange(true)
  }

  // "다 말했어요": 시간이 남았어도 연습 한 번으로 센다
  function finish() {
    setStartedAt(null)
    onPracticingChange(false)
    record('')
  }

  // "그만두기": 이번 연습은 세지 않는다
  function cancel() {
    setStartedAt(null)
    onPracticingChange(false)
    setPracticeStatus('연습을 멈췄어요. 이번 연습은 세지 않아요.')
  }

  function changeDraft(text: string) {
    setDraft(text)
    setAnswerStatus('')
  }

  async function saveAnswer(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (countLetters(draft) > answerMax) {
      setAnswerError(`답은 ${answerMax}자까지 쓸 수 있어요.`)
      return
    }
    const sent = draft
    setSaving(true)
    setAnswerError('')
    setAnswerStatus('')
    // 이 답을 읽어 올 때 받은 저장 번호를 같이 보낸다. 그사이 다른 곳에서 답을 저장했으면 서버가 409 로 거절한다
    const result = await api<InterviewQuestion>('PUT', `/api/interview/questions/${questionId}/answer`, {
      answer: sent,
      revision: base.revision,
    })
    const saved = result.data
    if (result.ok && saved !== null) {
      // 저장된 답은 칸이 닫혔어도 목록에 넣는다 (더 새 값만 들어간다)
      onUpdated(saved)
      if (!alive.current) {
        // 칸이 이미 닫혔다 (저장 답을 기다리는 사이 다른 질문을 펼침). 저장했으니 탭에 맡겨 둔 글을 지운다
        // ("저장하지 못한 내 글" 상자가 있었으면 그것만 남긴다)
        if (meId !== null) {
          if (unsaved === null) {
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
      // 서버가 앞뒤 빈칸을 뗀 답으로 칸을 맞춘다 (저장하는 동안 칸이 잠겨 있어서 그사이 쓴 글은 없다).
      // 탭에 맡겨 둔 글은 위의 useEffect 가 지운다
      setBase({ answer: saved.answer, revision: saved.answerRevision })
      setDraft(saved.answer)
      setAnswerStatus(saved.answer === '' ? '답을 지웠어요.' : '답을 저장했어요.')
    } else if (!alive.current) {
      // 칸이 이미 닫혔다 (넘어갈 때 "저장하지 않고 넘어갈까요?"에 그렇다고 했거나, 로그인이 풀려 로그인 화면으로 갔다).
      // 쓰던 글은 탭에 맡겨 둔 그대로 남는다. 같은 계정으로 이 질문을 다시 열면 되살아난다
      return
    } else {
      setAnswerError(result.message)
      if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
        // 다른 탭(또는 다른 기기)에서 먼저 저장한 답이 있다. 그 답을 모르고 덮어쓰지 않도록,
        // 최신 답을 받아 와서 답 칸에 넣고, 내가 쓴 글은 아래 "저장하지 못한 내 글"에 남겨 둔다.
        // 받아 오는 동안에도 답 칸을 잠가 둔다 (그사이 쓴 글이 최신 답에 덮이지 않게)
        const fresh = await onReload()
        const latest = fresh?.questions.find((q) => q.id === questionId)
        if (latest !== undefined && alive.current) {
          setUnsaved(sent)
          setDraft(latest.answer)
          setBase({ answer: latest.answer, revision: latest.answerRevision })
        }
      } else if (result.status === 404 && result.code !== ACCOUNT_CHANGED) {
        // 다른 탭에서 이 질문을 지웠다. 목록을 다시 받으면 이 칸은 닫히지만, 쓰던 글은 탭에 맡겨 둔 그대로라
        // 면접 연습 화면 위쪽의 "저장하지 못한 내 글" 상자로 옮겨진다 (InterviewPage 의 keepOrphans, Codex 3차 2번)
        onReload(result.message)
      }
    }
    setSaving(false)
  }

  // "저장하지 못한 내 글"을 답 칸에 다시 넣는다. 이제 저장하면 방금 받아 온 최신 답 대신 이 글이 들어간다 (내가 보고 고른 일)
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

  // 칸에 쓴 글자 수 (이모지도 한 글자). 칸이 막는 수(letterLimit)와 같게 앞뒤 빈칸까지 센다.
  // 서버는 앞뒤 빈칸을 뗀 뒤 세므로, 이 수가 한도 안이면 서버도 받는다.
  // 한도를 넘는 글은 칠 수 없지만, 다시 넣은 초안이나 "답 칸에 다시 넣기"로 넘칠 수 있다. 그때는 빨갛게 보이고 저장이 막힌다
  const letters = countLetters(draft)
  const tooLong = letters > answerMax
  const busy = locked || saving || recording

  return (
    <div className="practice">
      <section className="practice-timer" aria-label="시간 재며 연습하기">
        <p className="sub small">시간을 정하고 소리 내어 답해 보세요. 다 말했거나 시간이 끝나면 연습 한 번으로 적어 둬요.</p>
        <div className="segmented three" role="radiogroup" aria-label="연습 시간">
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
        {/* 남은 시간. 1초마다 바뀌므로 화면 읽기 프로그램이 계속 읽지 않게 한다 (끝났을 때만 아래 status 로 알린다) */}
        <p className={running && left <= 10 ? 'clock soon' : 'clock'} aria-hidden="true">
          {clockText(left)}
        </p>
        <div className="button-row">
          {running ? (
            <>
              <button type="button" className="btn-primary" onClick={finish}>
                다 말했어요
              </button>
              <button type="button" className="btn-secondary" onClick={cancel}>
                그만두기
              </button>
            </>
          ) : (
            <button type="button" className="btn-primary" disabled={busy} onClick={start}>
              연습 시작 ({durationText(seconds)})
            </button>
          )}
        </div>
        {practiceError !== '' && (
          <p className="error" role="alert">
            {practiceError}
          </p>
        )}
        <p className="status" role="status">
          {practiceStatus}
        </p>
      </section>

      {/* 연습하는 동안에는 적어 둔 답을 가린다 (보고 읽지 않고 말해 보게). 가리기만 하므로 쓰던 글은 그대로 남는다 */}
      <form className="answer-form" onSubmit={saveAnswer} noValidate hidden={running}>
        <label>
          내 답 (적어 두면 다음에 다시 볼 수 있어요)
          <textarea value={draft} rows={8} disabled={saving} {...letterLimit(draft, answerMax, changeDraft)} />
        </label>
        <p className={tooLong ? 'counter over' : 'counter'}>
          {letters} / {answerMax}자
        </p>
        {draft !== base.answer && !saving && <p className="sub small">아직 저장하지 않은 글이 있어요.</p>}

        {unsaved !== null && (
          <div className="unsaved-box">
            <p className="small">
              저장하지 못한 내 글이에요. 다른 곳에서 저장한 최신 답을 위 칸에 불러왔어요. 내 글이 맞다면 "답 칸에 다시 넣기"를 누른
              뒤 저장해 주세요.
            </p>
            <textarea value={unsaved} rows={4} readOnly aria-label="저장하지 못한 내 글" />
            <div className="button-row">
              <button type="button" className="btn-secondary" disabled={saving} onClick={restoreUnsaved}>
                답 칸에 다시 넣기
              </button>
              <button type="button" className="text-button" disabled={saving} onClick={dropUnsaved}>
                버리기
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
            답 저장
          </button>
          <button type="button" className="text-button danger" disabled={busy} onClick={onDelete}>
            이 질문 지우기
          </button>
        </div>
      </form>
    </div>
  )
}

export default InterviewPractice
