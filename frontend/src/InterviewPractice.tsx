// 이 파일 한눈에 보기: InterviewPractice.tsx
// ==========================================================================
// [질문을 펼치면 생기는 두 가지 연습]
// 위에는 시간 재기, 아래에는 답을 쓰는 칸이 있어요. 90초를 골라 시작하고 40초 만에
// '다 말했어요'를 누르면 연습 한 번을 서버에 기록해요. '그만두기'를 누르면 세지 않아요.
// 말한 내용을 녹음하지 않아요. 답은 따로 입력하고 '답 저장'을 눌러야 서버에 남아요.
//
// [글이 어디에 있는지 먼저 구분해요]
// base는 서버에서 읽은 답과 그 답의 판 번호예요. draft는 지금 쓰는 글이에요.
// unsaved는 다른 곳에서 먼저 저장해 바로 덮어쓸 수 없을 때 따로 보여 줄 글이에요.
// 서버의 최신 답과 내 초안을 동시에 보게 해서 어떤 답을 남길지 직접 고르도록 해요.
// ==========================================================================

import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId } from './api'
import { ANSWER_DRAFT, loadDraft, removeDraft, saveDraft } from './drafts'
import { countLetters, letterLimit } from './letters'
import { clockText, durationText, PRACTICE_SECONDS, restoreAnswerDraft, secondsLeft } from './practice'
import type { InterviewData, InterviewQuestion } from './types'
import { useSettingsPreferences } from './settingsPreferences'
import { tr } from './i18n'

// 부모인 InterviewPage가 질문 정보와 함께 넘겨주는 함수들이에요. on으로 시작하는 이름은
// 여기서 일어난 일을 부모에게 알리는 데 써요. 예를 들어 onUpdated(질문)는 목록의 같은 줄을 갱신해요.
type Props = {
  question: InterviewQuestion
  answerMax: number // 답 최대 글자 수
  locked: boolean // 목록을 바꾸는 중(질문 지우기 등)이면 true. 버튼을 막는다
  onUpdated: (question: InterviewQuestion) => void // 서버가 돌려준 이 질문의 새 값을 목록에 알린다
  onReload: (message?: string) => Promise<InterviewData | null> // 내 질문을 다시 받아 온다 (message 는 목록 위에 보여 줄 안내)
  onDirtyChange: (dirty: boolean) => void // 저장하지 않은 글이 생기거나 없어지면 알린다
  onPracticingChange: (practicing: boolean) => void // 시간 재기가 시작되거나 끝나면 알린다
  recallCheck: ReactNode
  onRate?: (level: number) => Promise<boolean>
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
  // 이 화면의 회원 번호. 쓰던 글을 이 회원 이름으로 탭에 맡겨 둔다 (다른 계정 화면은 읽지 않는다)
  const [meId] = useState(getCurrentUserId)
  // 이 칸을 열 때, 탭에 맡겨 둔 쓰던 글이 있으면 되살린다 (로그인이 풀려 다시 로그인했거나, 새로고침했거나, 다른 메뉴에 다녀온 경우)
  // useState에 함수를 넘기면 처음 열 때만 계산해요. 회원과 질문 번호를 함께 써서 글을 찾아요.
  // 서버 답도 같이 넘겨야 예전 판에서 시작한 초안으로 새 답을 가리지 않아요.
  const [restored] = useState(() =>
    restoreAnswerDraft(meId === null ? null : loadDraft(ANSWER_DRAFT, meId, questionId), question),
  )

  const [seconds, setSeconds] = useState(60)
  const [startedAt, setStartedAt] = useState<number | null>(null)
  const [now, setNow] = useState(0)
  const [rate, setRate] = useState(false)
  // recording은 연습 한 번을 서버에 기록하고 있는지예요. 마이크를 켜는 기능은 없어요.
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
  // restored는 복원 결과 묶음이고 그 안의 restored는 결과 종류예요. 같은 판이면 'same',
  // 판이 바뀌어 따로 보여 줄 글이 있으면 'changed', 알릴 일이 없으면 빈 안내를 보여 줘요.
  const [answerStatus, setAnswerStatus] = useState(
    restored.restored === 'same'
      ? tr('저장하지 않고 두었던 글을 다시 불러왔어요. 확인한 뒤 "답 저장"을 눌러 주세요.')
      : restored.restored === 'changed'
        ? tr('쓰다 둔 글을 다시 불러왔어요. 그사이 다른 곳에서 답이 저장되어서 아래 상자에 넣어 두었어요.')
        : '',
  )
  // 이 칸이 아직 화면에 있는지. 저장 답이 늦게 와서 그사이 칸이 닫혔으면(다른 질문을 펼침),
  // 이 칸의 "저장하지 않은 글" 표시를 바꾸지 않는다 (지금 펼친 다른 질문의 표시를 잘못 바꾸지 않게)
  const alive = useRef(true)

  // 조건 ? A : B로 연습 중에는 계산한 남은 초, 시작 전에는 선택한 전체 시간을 보여 줘요.
  const running = startedAt !== null
  const left = running ? secondsLeft(startedAt, seconds, now) : seconds

  // 연습 한 번을 서버에 적는다 (횟수 + 1, 마지막 연습 날). prefix = 안내 앞에 붙일 말
  // useCallback은 맨 아래에 적힌 질문 번호와 부모 함수들이 그대로면 같은 함수를 써요.
  // 시계가 화면을 자주 갱신해도 이 함수를 쓰는 타이머를 계속 다시 만들 필요가 없어요.
  const record = useCallback(
    async (prefix: string) => {
      setRate(true)
      setRecording(true)
      setPracticeError('')
      // 예를 들어 7번 질문이면 POST /api/interview/questions/7/practice로 한 번 했다고 알려요.
      // 답 글은 보내지 않아요. 화면의 횟수도 임의로 1 올리지 않고 서버가 준 최신 숫자를 보여 줘요.
      const result = await api<InterviewQuestion>('POST', `/api/interview/questions/${questionId}/practice`)
      setRecording(false)
      const saved = result.data
      if (result.ok && saved !== null) {
        onUpdated(saved)
        setPracticeStatus(tr('{0}연습을 적어 두었어요. 이 질문은 지금까지 {1}번 연습했어요.', prefix, saved.practiceCount))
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
  // useEffect는 화면을 그린 뒤 실행할 일을 등록해요. 시작 시각이 없으면 여기서 돌아가요.
  useEffect(() => {
    if (startedAt === null) {
      return
    }
    // 250밀리초마다 실제 현재 시각을 다시 읽어요. 반복된 횟수로 시간을 세면 탭이 잠든 동안
    // 시계가 밀려요. 실제 시작 시각에서 계산하므로 2초 늦게 불려도 그만큼 남은 시간이 줄어요.
    const id = window.setInterval(() => {
      const current = Date.now()
      setNow(current)
      if (secondsLeft(startedAt, seconds, current) === 0) {
        // 0이 됐을 때는 반복을 먼저 끊고 부모에게 종료를 알려요. 다음 반복에서 두 번 세지 않도록 해요.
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

  // 이 칸이 사라질 때(질문을 접거나, 다른 탭에서 지워져 목록에서 빠질 때) "저장하지 않은 글", "재는 중" 표시를 내려 둔다.
  // 그래야 사라진 칸 때문에 다른 질문을 펼칠 때 쓸데없는 확인 창이 뜨지 않는다
  useEffect(() => {
    alive.current = true
    // 여기서 돌려준 함수가 연습 칸이 사라질 때 실행돼요. 브라우저에 맡긴 글은 이 코드가 지우지 않아요.
    return () => {
      alive.current = false
      onDirtyChange(false)
      onPracticingChange(false)
    }
  }, [onDirtyChange, onPracticingChange])

  // 답 칸과 상자의 글이 바뀔 때마다: 쓰던 글을 탭에 맡겨 두거나(저장하지 않은 글이 있을 때) 지우고(저장한 답과 같아졌을 때),
  // "저장하지 않은 글이 있음"을 목록에 알린다 (다른 질문을 펼치거나 떠날 때 물어보게).
  // 같은 탭과 계정에서 초안을 다시 읽을 수 있어요. 브라우저가 저장을 막았거나 용량이 부족하면 남지 않을 수 있어요.
  const questionText = question.question
  useEffect(() => {
    if (meId !== null) {
      // 입력 칸이 서버 값과 같고 따로 남은 글도 없다면 이 질문의 임시 저장이 더 필요하지 않아요.
      if (draft === base.answer && unsaved === null) {
        removeDraft(ANSWER_DRAFT, meId, questionId)
      } else {
        // 글과 함께 쓰기 시작한 판 번호와 질문 문구도 남겨요. 나중에 질문이 삭제되어도
        // 어떤 질문에 쓰던 글인지 알 수 있어요. 저장한 답과 정말 다른지는 edited에 적어 둬요.
        saveDraft(ANSWER_DRAFT, meId, questionId, {
          text: draft,
          revision: base.revision,
          question: questionText,
          unsaved,
          edited: draft !== base.answer,
        })
      }
    }
    // 둘 중 하나라도 있으면(||) 부모에게 저장하지 않은 글이 있다고 알려요.
    onDirtyChange(draft !== base.answer || unsaved !== null)
  }, [meId, questionId, questionText, draft, base, unsaved, onDirtyChange])

  // 목록에서 이 질문의 더 새 답을 받았을 때 (다른 탭에서 저장한 답을 "다시 받기"로 알게 됨, 지우기가 409 를 받은 뒤 등):
  // 답 칸을 그 답으로 맞추고, 쓰던 글이 있었으면 버리지 않고 "저장하지 못한 내 글" 상자로 옮긴다.
  // 사람이 새 답을 본 뒤에 다시 고르게 한다 (Codex 3차 7번). 저장하는 중이면 저장의 답이 맞춘다
  const [knownRevision, setKnownRevision] = useState(question.answerRevision)
  // 예를 들어 내가 2판을 보는 동안 다른 탭에서 3판을 저장했다면 새로 받은 3판을 기준으로 삼아요.
  // 이미 본 번호를 기억해 같은 질문을 다시 그릴 때마다 똑같은 이동을 되풀이하지 않아요.
  if (question.answerRevision !== knownRevision) {
    setKnownRevision(question.answerRevision)
    if (question.answerRevision > base.revision && !saving) {
      // 기존 답이나 새 답과 같으면 별도로 보관할 필요가 없어요. 둘 다 다른 글이면 기존 보관 글과
      // 빈 줄로 연결해요. 그 뒤에야 새 답을 입력 칸으로 옮겨요.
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

  // 연습 시작을 누른 순간이에요. Date.now() 한 번으로 시작과 현재를 같게 놓고 지난 안내를 비워요.
  // 이후부터 위의 타이머가 동작해요. 아직 기록 요청은 보내지 않아요.
  function start() {
    const time = Date.now()
    setRate(false)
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
    setPracticeStatus(tr('연습을 멈췄어요. 이번 연습은 세지 않아요.'))
  }

  // 글을 고칠 때마다 입력 상태를 바꾸고 이전에 띄운 '저장했어요'를 지워요. 지금 글은 새 글이니까요.
  function changeDraft(text: string) {
    setDraft(text)
    setAnswerStatus('')
  }

  // 입력 폼을 제출할 때 페이지가 새로 열리지 않게 해요. 복구한 초안이 한도를 넘으면
  // 직접 줄일 때까지 서버에 보내지 않아요. 글자 수와 입력 제한은 둘 다 letters.ts 기준이에요.
  async function saveAnswer(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (countLetters(draft) > answerMax) {
      setAnswerError(tr('답은 {0}자까지 쓸 수 있어요.', answerMax))
      return
    }
    // sent는 제출한 순간의 글이에요. 답을 기다리기 시작하면 saving으로 입력과 중복 저장 버튼을 잠가요.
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
    // 서버에서 실제 저장한 글과 새 판 번호를 받으면 먼저 부모 목록을 갱신해요.
    // 저장 요청 뒤 칸이 이미 닫혔는지에 따라 그다음 임시 저장 정리 방법이 달라요.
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
            // 답은 저장됐지만 아래 보관함에 별도 글이 남은 경우예요. edited를 false로 두어
            // 저장된 답을 새 초안으로 또 옮기지 않도록 해요.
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
      setAnswerStatus(saved.answer === '' ? tr('답을 지웠어요.') : tr('답을 저장했어요.'))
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
        // find는 질문 목록에서 같은 번호를 찾아요. 다시 읽지 못했거나 그사이 닫았다면 바꾸지 않아요.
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
    // '답 칸에 다시 넣기'는 글을 옮기기만 해요. 아직 서버의 최신 답은 그대로예요.
    // 그 내용을 서버에도 남기고 싶을 때 별도로 '답 저장'을 눌러요.
    setDraft(unsaved)
    setUnsaved(null)
    setAnswerError('')
  }

  // 보관함의 글만 버려요. 위에 표시 중인 서버 답이나 연습 기록은 건드리지 않아요.
  function dropUnsaved() {
    setUnsaved(null)
  }

  // 입력한 글의 코드 포인트 수를 세요. letterLimit과 같이 앞뒤 빈칸도 포함해요.
  // 서버는 앞뒤 빈칸을 뗀 뒤 세요. 저장할 때는 글자 수와 함께 질문과 판 번호도 확인해요.
  // 한도를 넘는 글은 칠 수 없지만, 다시 넣은 초안이나 "답 칸에 다시 넣기"로 넘칠 수 있다. 그때는 빨갛게 보이고 저장이 막힌다
  const letters = countLetters(draft)
  const tooLong = letters > answerMax
  // ||는 하나라도 맞으면 참이에요. 목록 변경, 답 저장, 횟수 기록 중 하나라도 진행 중인지 모아요.
  const busy = locked || saving || recording

  // 아래 JSX에서 PRACTICE_SECONDS.map은 60·90·120초 중 하나를 고르는 버튼을 만들어요.
  // running 값으로 시작과 중지 버튼을 바꾸고, 답 칸을 잠깐 숨겨요. 숨겼다고 draft를 비우지는 않아요.
  // 시계의 숫자 표시는 clockText에서 만들고, 답의 글자 수와 저장 버튼 상태는 위 계산을 사용해요.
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
        {/* 남은 시간. 1초마다 바뀌므로 화면 읽기 프로그램이 계속 읽지 않게 한다 (끝났을 때만 아래 status 로 알린다) */}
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

      {/* 연습하는 동안에는 적어 둔 답을 가린다 (보고 읽지 않고 말해 보게). 가리기만 하므로 쓰던 글은 그대로 남는다 */}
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
