import { useCallback, useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import InterviewPractice from './InterviewPractice'
import { setLeaveGuard } from './leaveGuard'
import { mergeList, mergeQuestion, practiceSummary } from './practice'
import type { InterviewData, InterviewQuestion } from './types'

type Props = {
  onBack: () => void // "← 메뉴로"
}

// 면접 연습 (메뉴 > 면접 연습). AI 없이 혼자 연습하는 쉬운 판이다.
// 질문 목록에서 하나를 누르면 그 자리에 연습 칸(InterviewPractice)이 펼쳐진다: 시간을 재며 말해 보고, 답을 적어 둔다.
// 처음 쓰는 사람에게는 서버가 내 상황(취업 준비 중, 대학생 ...)의 기본 질문을 한 번 복사해 준다. 질문은 더하고 지울 수 있다
function InterviewPage({ onBack }: Props) {
  const [data, setData] = useState<InterviewData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 펼친 질문 번호 (없으면 null)
  const [openId, setOpenId] = useState<number | null>(null)
  const [newQuestion, setNewQuestion] = useState('')
  // 질문을 더하거나 지우는 동안 true. 버튼을 막는다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // 목록을 받아 오거나 바꾸는 요청마다 1 늘리는 번호. 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않게 한다
  const latest = useRef(0)
  // 펼친 질문에 저장하지 않은 글이 있는지, 시간을 재고 있는지 (다른 질문을 펼치거나 메뉴로 돌아갈 때 물어본다)
  const dirty = useRef(false)
  const practicing = useRef(false)

  // 화면이 처음 뜰 때 내 질문을 받아 온다. 아직 기본 질문을 받기 전이면 받아 달라고 한다
  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
      let result: ApiResult<InterviewData> = await api<InterviewData>('GET', '/api/interview')
      if (!cancelled && result.ok && result.data !== null && !result.data.ready) {
        // 처음 쓰는 사람: 내 상황의 기본 질문을 복사해 달라고 한다 (탭 두 개가 같이 보내도 서버는 한 번만 복사한다)
        result = await api<InterviewData>('POST', '/api/interview/start')
      }
      if (cancelled || mine !== latest.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [])

  // 내 질문을 다시 받아 온다 (다른 탭에서 바뀐 것을 알았을 때). 받아 온 값을 돌려주고, 늦은 답이면 null.
  // 펼쳐 둔 질문이 없어졌으면(다른 탭에서 지움) 접는다. message 를 주면 목록 위에 보여 준다 (접히는 칸 안의 안내는 사라지므로)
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
    setData((prev) => ({ ...next, questions: mergeList(prev?.questions, next.questions) }))
    setOpenId((id) => (id !== null && next.questions.some((q) => q.id === id) ? id : null))
    return next
  }, [])

  // 연습 칸이 서버에서 받은 질문 하나의 새 값을 목록에 넣는다 (더 새 값만 받아들인다. practice.ts 의 mergeQuestion)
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

  // 펼친 질문을 떠나도 되는지 묻는다. 저장하지 않은 글이나 재고 있는 시간이 있으면 확인 창을 띄운다
  const canLeave = useCallback(() => {
    if (practicing.current && !window.confirm('연습 시간을 재고 있어요. 멈추고 넘어갈까요? (이번 연습은 세지 않아요)')) {
      return false
    }
    if (dirty.current && !window.confirm('저장하지 않은 답이 있어요. 저장하지 않고 넘어갈까요?')) {
      return false
    }
    dirty.current = false
    practicing.current = false
    return true
  }, [])

  // 이 화면이 떠 있는 동안: 아래·왼쪽 메뉴로 다른 칸에 갈 때도 위의 canLeave 로 묻고(App 이 leaveGuard 로 부른다),
  // 저장하지 않은 글이 있으면 새로고침하거나 브라우저 탭을 닫을 때 브라우저가 "떠날까요?"를 묻게 한다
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

  // 질문을 누르면 펼치고, 펼친 질문을 다시 누르면 접는다
  function toggle(id: number) {
    if (!canLeave()) {
      return
    }
    setOpenId((current) => (current === id ? null : id))
    setError('')
    setStatus('')
  }

  // 질문 더하기·지우기를 보내고, 성공하면 서버가 돌려준 내 질문 전부로 바꾼다. 성공하면 true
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

  async function addQuestion(event: { preventDefault: () => void }) {
    event.preventDefault()
    const ok = await change('POST', '/api/interview/questions', { question: newQuestion }, '질문을 더했어요. 목록 맨 아래에 있어요.')
    if (ok) {
      setNewQuestion('')
    }
  }

  async function removeQuestion(question: InterviewQuestion) {
    if (!window.confirm(`이 질문을 지울까요?\n"${question.question}"\n적어 둔 답과 연습 기록도 같이 지워져요.`)) {
      return
    }
    const ok = await change('DELETE', `/api/interview/questions/${question.id}`, undefined, '질문을 지웠어요.')
    if (ok) {
      dirty.current = false
      practicing.current = false
      setOpenId(null)
    }
  }

  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" className="text-button back-link" onClick={() => canLeave() && onBack()}>
            ← 메뉴로
          </button>
          <h1>면접 연습</h1>
        </div>
      </div>
      <p className="sub">질문을 눌러 시간을 재며 소리 내어 답해 보세요. 답을 글로 적어 두면 다음에 다시 볼 수 있어요.</p>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="interview">
          <section className="panel" aria-labelledby="question-list-title">
            <h2 id="question-list-title">
              내 질문{' '}
              <span className="sub small">
                {data.questions.length} / {data.limit}
              </span>
            </h2>
            {data.questions.length === 0 && <p className="sub small">질문이 없어요. 아래에서 더해 주세요.</p>}
            {error !== '' && (
              <p className="error" role="alert">
                {error}
              </p>
            )}
            <p className="status" role="status">
              {status}
            </p>
            <ul className="question-list">
              {data.questions.map((q, index) => (
                <li key={q.id} className={q.id === openId ? 'open' : undefined}>
                  <button
                    type="button"
                    className="question-button"
                    aria-expanded={q.id === openId}
                    disabled={busy}
                    onClick={() => toggle(q.id)}
                  >
                    <span className="question-text">
                      {index + 1}. {q.question}
                    </span>
                    <span className="sub small">
                      {practiceSummary(q.practiceCount, q.lastPracticedOn)}
                      {q.answer !== '' ? ' · 답 적어 둠' : ''}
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
                      onDelete={() => removeQuestion(q)}
                    />
                  )}
                </li>
              ))}
            </ul>
          </section>

          <section className="panel" aria-labelledby="question-new-title">
            <h2 id="question-new-title">질문 더하기</h2>
            {data.questions.length >= data.limit ? (
              <p className="sub small">질문은 {data.limit}개까지 만들 수 있어요. 더하려면 하나를 지워 주세요.</p>
            ) : (
              <form className="question-new" onSubmit={addQuestion} noValidate>
                <label>
                  새 질문 ({data.questionMax}자 이하)
                  <input
                    type="text"
                    value={newQuestion}
                    maxLength={data.questionMax}
                    placeholder="예: 우리 회사를 어떻게 알게 되었나요?"
                    disabled={busy}
                    onChange={(event) => setNewQuestion(event.target.value)}
                  />
                </label>
                <button type="submit" className="btn-primary" disabled={busy}>
                  질문 더하기
                </button>
              </form>
            )}
          </section>
        </div>
      )}
    </>
  )
}

export default InterviewPage
