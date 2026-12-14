// 이 파일 한눈에 보기: RecommendPage.tsx
// ==========================================================================
// [추천 룰렛에서 '산책'을 뽑아 내 일정에 넣는 과정]
// PlannerApp에서 추천을 열면 서버의 내 추천 목록을 받아요. '돌리기'를 누르면 브라우저가
// 항목 하나를 고르고 잠깐 다른 제목들을 보여 준 다음 결과에서 멈춰요. 여기까지는 일정이 없어요.
// 시작과 끝을 정해 '오늘 일정에 넣기'를 눌러야 선택한 제목으로 일정 저장을 요청해요.
//
// [파일을 나눠 읽어요]
// 어떤 항목을 고를지는 roulette.ts, 한국 날짜와 추천 시각은 koreaTime.ts, 같은 내용으로
// 저장을 재시도할 때 쓸 번호는 requestIds.ts에서 구해요. 이 파일은 클릭, 화면 표시와 서버 요청을
// 이어 줘요. 추천 목록을 바꾸는 요청과 달력에 일정을 넣는 요청의 주소가 서로 달라요.
// ==========================================================================

// import는 다른 파일이 공개한 기능을 가져와요. type으로 가져온 이름은 실제 값을 만들지 않고
// TypeScript가 서버 응답이나 입력 데이터의 모양을 검사할 때 써요.
import { useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { koreanDate, timeRange } from './dates'
import { letterLimit } from './letters'
import { nextHourRange, seoulToday } from './koreaTime'
import { pendingRequest, type PendingRequest } from './requestIds'
import { pickItem, spinFrames } from './roulette'
import { PrivateCheck } from './ScheduleFields'
import type { RecommendCategory, RecommendData, RecommendItem, Schedule } from './types'

// 돌아가는 동안 글자를 바꾸는 간격(밀리초)과 바꾸는 횟수. 70ms × 12번 = 0.84초쯤 돈다
const FRAME_MS = 70
const FRAME_COUNT = 12

// 룰렛이 멈춘 결과. 그 항목을 나중에 지워도 결과 글자는 그대로 남는다
type Picked = { categoryId: number; title: string }

// 도는 중인 룰렛: 차례로 보여 줄 글자들과 멈출 결과
// string[]은 글자 여러 개의 목록이에요. frames는 '우동, 카레, 김밥'처럼 잠깐씩 보여 줄
// 제목의 순서이고, result는 멈추고 나서 일정에 쓸 최종 항목이에요.
type Spin = { frames: string[]; result: Picked }

// 운영체제에서 "동작 줄이기"를 켠 사람이면 true. 그러면 룰렛이 돌지 않고 바로 결과를 보여 준다
function prefersReducedMotion() {
  // &&는 왼쪽이 맞을 때만 오른쪽을 봐요. 브라우저에 설정을 물어볼 기능이 있을 때만 실행해요.
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

// 보던 목록이 새 목록들에도 있으면 그대로, 없으면(처음이거나 사라졌으면) 첫 목록
function keepCategory(previous: number | null, categories: RecommendCategory[]) {
  // some은 하나라도 조건을 만족하는지 물어요. 선택하던 번호가 사라졌다면 첫 목록으로,
  // 추천 목록이 하나도 없다면 null로 둬요. 배열에서 첫 자리는 0이에요.
  if (previous !== null && categories.some((c) => c.id === previous)) {
    return previous
  }
  return categories.length > 0 ? categories[0].id : null
}

// 추천 화면 (아래/왼쪽 메뉴의 "추천").
// 목록(예: 저녁 메뉴, 오늘 할 일)을 고르고 "돌리기"를 누르면 그 목록에서 하나를 무작위로 골라 준다. 고르는 일은 화면이 한다.
// 고른 것은 "오늘 일정에 넣기"로 내 캘린더의 오늘 일정이 된다. 목록의 항목은 아래에서 더하고 지울 수 있다.
// 처음 쓰는 사람에게는 서버가 내 상황(교대 근무, 대학생 ...)의 기본 목록을 한 번 복사해 준다
function RecommendPage() {
  // React의 useState는 지금 값과 바꾸는 함수를 줘요. 처음에는 data가 null이라 목록을
  // 기다리는 안내가 보이고, setData로 답을 넣으면 실제 화면을 그려요.
  const [data, setData] = useState<RecommendData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 지금 고른 목록 번호
  const [categoryId, setCategoryId] = useState<number | null>(null)
  // 룰렛. spin = 도는 중이면 그 내용, shown = 창에 보이는 글자 (tick 은 글자가 바뀔 때마다 1씩 늘어서 움직임을 다시 시작시킨다)
  const [spin, setSpin] = useState<Spin | null>(null)
  const [shown, setShown] = useState<{ text: string; tick: number } | null>(null)
  // 처음에는 고른 결과가 없어서 null이에요. 회전이 끝나 picked가 채워지면 일정 입력 칸이 나타나요.
  const [picked, setPicked] = useState<Picked | null>(null)
  // "오늘 일정에 넣기" 칸
  const [startTime, setStartTime] = useState('09:00')
  const [endTime, setEndTime] = useState('10:00')
  const [privateToMe, setPrivateToMe] = useState(false)
  const [todayError, setTodayError] = useState('')
  const [todayStatus, setTodayStatus] = useState('')
  // 목록 고치기 칸
  const [newTitle, setNewTitle] = useState('')
  const [listError, setListError] = useState('')
  const [listStatus, setListStatus] = useState('')
  // 서버에 보내는 동안 true. 버튼과 입력을 막는다 (두 번 누르기, 보내는 사이 목록 바꾸기를 막는다)
  const [busy, setBusy] = useState(false)
  // 목록을 다시 받아 오고 싶을 때 1 늘린다 (다른 탭에서 목록이 바뀐 것을 알았을 때)
  const [reloadKey, setReloadKey] = useState(0)

  // 방금 멈춘 항목의 id. 다음에 같은 것이 연달아 나오지 않게 한다.
  // 목록 안의 자리(몇 번째)로 기억하면, 앞쪽 항목을 지운 뒤 자리가 당겨져서 같은 항목이 또 나올 수 있었다 (roulette.ts 의 pickItem)
  // useRef는 다시 그려도 .current에 지난 값을 기억해요. 다음 뽑기에서만 쓸 번호는
  // 화면에 직접 표시할 필요가 없어서 useState와 구분해요.
  const lastPickedId = useRef<number | null>(null)
  // "오늘 일정에 넣기"를 보냈는데 성공을 확인하지 못한 것. 같은 내용으로 다시 누르면 같은 요청 번호를 보내서
  // 일정이 두 개 생기지 않는다 (독립 리뷰 C3, 내 캘린더의 "일정 추가"와 같은 방법)
  const todayPending = useRef<PendingRequest<Record<string, unknown>> | null>(null)
  // 목록을 받아 오거나 바꾸는 요청을 보낼 때마다 1 늘리는 번호. 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않게 한다
  const latest = useRef(0)

  // 화면이 처음 뜰 때(그리고 다시 받아 오기를 부탁받으면) 내 추천 목록을 받아 온다
  // useEffect는 화면을 그린 뒤 실행할 일을 등록해요. 맨 끝에 [reloadKey]를 두어 처음 열거나
  // 다시 읽기 번호가 바뀌었을 때 목록을 요청해요. 타자를 칠 때마다 요청하지 않아요.
  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
      // async 함수 안에서 await가 답을 기다려요. ready가 false인지 확인하는 이유는
      // 처음 사용하는 경우와 이미 받은 항목을 사용자가 모두 지운 경우를 구분하기 위해서예요.
      let result: ApiResult<RecommendData> = await api<RecommendData>('GET', '/api/recommend')
      if (!cancelled && result.ok && result.data !== null && !result.data.ready) {
        // 처음 쓰는 사람: 내 상황의 기본 목록을 복사해 달라고 한다 (탭 두 개가 같이 보내도 서버는 한 번만 복사한다)
        result = await api<RecommendData>('POST', '/api/recommend/start')
      }
      // 닫은 화면이거나 이미 새 요청을 보냈다면 이 응답이 현재 목록을 덮지 않도록 여기서 끝내요.
      if (cancelled || mine !== latest.current) {
        return
      }
      const next = result.data
      if (result.ok && next !== null) {
        setData(next)
        setCategoryId((previous) => keepCategory(previous, next.categories))
        setLoadError('')
      } else {
        setLoadError(result.message)
      }
    }
    load()
    // 화면을 떠나거나 다시 읽기 직전에 React가 부를 함수예요. 이전 요청이 쓸 표시만 바꿔요.
    return () => {
      cancelled = true
    }
  }, [reloadKey])

  // 룰렛이 도는 동안: FRAME_MS 마다 글자를 하나씩 바꿔 보여 주다가 마지막 글자(결과)에서 멈춘다.
  // 도는 중에 다른 메뉴로 가서 이 화면이 사라지면 타이머도 같이 멈춘다 (return 의 clearInterval)
  useEffect(() => {
    if (spin === null) {
      return
    }
    let i = 0
    // setInterval은 일정한 간격으로 반복해요. i는 화면에 보여 줄 위치라 0부터 시작해요.
    const id = window.setInterval(() => {
      const text = spin.frames[i]
      // previous는 바로 전 표시예요. ?.는 값이 없으면 읽기를 건너뛰고 ??는 그때 0을 써요.
      // tick은 같은 글자가 연달아 오더라도 표시가 몇 번 바뀌었는지 구분해요.
      setShown((previous) => ({ text, tick: (previous?.tick ?? 0) + 1 }))
      i += 1
      // 마지막 조각을 그리면 반복을 멈추고 이미 뽑아 둔 항목을 결과로 확정해요.
      if (i >= spin.frames.length) {
        window.clearInterval(id)
        setSpin(null)
        setPicked(spin.result)
      }
    }, FRAME_MS)
    return () => {
      window.clearInterval(id)
    }
  }, [spin])

  // find는 지금 선택한 번호와 같은 목록을 찾아요. 답이 아직 없거나 못 찾으면 undefined예요.
  // busy || spinning은 둘 중 하나라도 참이면 입력을 잠그겠다는 의미예요.
  const category = data?.categories.find((c) => c.id === categoryId)
  const spinning = spin !== null
  const locked = busy || spinning

  // 목록을 바꾸면 이전 목록의 결과와 안내를 지워요. 저녁 메뉴에서 뽑은 '김밥'이
  // 오늘 할 일 목록의 결과인 것처럼 보이지 않도록 마지막으로 뽑은 번호도 비워요.
  function chooseCategory(id: number) {
    setCategoryId(id)
    setPicked(null)
    setShown(null)
    lastPickedId.current = null
    setTodayError('')
    setTodayStatus('')
    setListError('')
    setListStatus('')
  }

  // "돌리기": 지금 목록에서 하나를 무작위로 고른다
  function startSpin() {
    // 목록을 못 찾았거나 항목이 0개이거나 이미 처리 중이면 여기서 멈춰요. 비어 있는 목록에서
    // 아래 items[final]을 읽으려 하면 가져올 항목 자체가 없어요.
    if (category === undefined || category.items.length === 0 || locked) {
      return
    }
    const items = category.items
    // pickItem은 배열에서의 자리를 줘요. 예를 들어 1이 오면 두 번째 항목이에요.
    // 다음 추첨을 위해 위치가 바뀌어도 같은 항목임을 알아볼 수 있는 id를 따로 보관해요.
    const final = pickItem(items, Math.random, lastPickedId.current)
    lastPickedId.current = items[final].id
    const result: Picked = { categoryId: category.id, title: items[final].title }
    // 일정 칸의 처음 시간: 다음 정각부터 한 시간 (한국 시간)
    // 한국 14시 20분이면 15시~16시로 채워요. 23시대에는 오늘 23시부터 다음 날 0시까지예요.
    const range = nextHourRange(new Date())
    setStartTime(range.startTime)
    setEndTime(range.endTime)
    setTodayError('')
    setTodayStatus('')

    // 기기에서 움직임 줄이기를 골랐으면 같은 추첨 결과를 타이머 없이 바로 보여 줘요.
    if (prefersReducedMotion()) {
      setShown((previous) => ({ text: result.title, tick: (previous?.tick ?? 0) + 1 }))
      setPicked(result)
      return
    }
    setPicked(null)
    // spinFrames가 만든 자리 번호들을 map으로 제목 목록으로 바꿔요. setSpin이 이 값을
    // 저장하면 위의 [spin]에 연결된 useEffect가 실행돼요.
    setSpin({ frames: spinFrames(items.length, final, Math.random, FRAME_COUNT).map((i) => items[i].title), result })
  }

  // '오늘 일정에 넣기'는 /api/schedules로 보내요. PlannerApp의 새 일정 창은 /api/schedules/range를 써요.
  // 서버의 CalendarController는 이 두 주소 모두 같은 일정 추가 메서드로 받아요.
  async function addToToday(event: { preventDefault: () => void }) {
    // 폼을 제출해도 브라우저가 페이지를 다시 열지 않도록 막고, 실제 뽑힌 값이 있는지 확인해요.
    event.preventDefault()
    if (picked === null || locked) {
      return
    }
    setBusy(true)
    setTodayError('')
    setTodayStatus('')
    // 오늘 = 누른 순간의 한국 날짜 (화면을 밤새 열어 두었어도 누른 날)
    // 현재 시각의 한국 날짜와 사람이 고친 시각, 제목, 공개 여부를 묶어요. 기본 알림은 null이에요.
    // 예전 요청과 같으면 같은 번호, 시각 등이 달라지면 새 번호를 받아요.
    const pending = pendingRequest(todayPending.current, {
      date: seoulToday(new Date()),
      startTime,
      endTime,
      title: picked.title,
      remindMinutes: null,
      privateToMe,
    })
    todayPending.current = pending
    // ...pending.sent는 위에서 모은 각 값을 펼쳐 넣어요. 요청 번호까지 붙여 서버로 보내요.
    // 성공했을 때만 이전 시도를 비워요. 안내에는 서버가 실제로 저장한 날짜·시각·제목을 써요.
    const result = await api<Schedule>('POST', '/api/schedules', { ...pending.sent, requestId: pending.requestId })
    setBusy(false)
    const saved = result.data
    if (result.ok && saved !== null) {
      todayPending.current = null
      setTodayStatus(`${koreanDate(saved.date)} ${timeRange(saved)}에 "${saved.title}" 일정을 넣었어요. 내 캘린더에서 볼 수 있어요.`)
    } else {
      setTodayError(result.message)
    }
  }

  // 목록 바꾸기(항목 더하기·지우기)를 보내고, 성공하면 서버가 돌려준 내 목록 전부로 바꾼다. 성공하면 true
  async function change(method: 'POST' | 'DELETE', path: string, body: unknown, done: string) {
    // 일정 저장과 별개인 추천 항목 관리예요. POST는 추가, DELETE는 삭제예요.
    // 목록을 다시 받는 작업과 같은 번호표를 써서 늦게 온 옛 답이 새 목록을 덮지 않게 해요.
    const mine = ++latest.current
    setBusy(true)
    setListError('')
    setListStatus('')
    const result = await api<RecommendData>(method, path, body)
    setBusy(false)
    if (mine !== latest.current) {
      return false
    }
    const next = result.data
    if (result.ok && next !== null) {
      setData(next)
      setCategoryId((previous) => keepCategory(previous, next.categories))
      setListStatus(done)
      return true
    }
    setListError(result.message)
    // 404(이미 지워진 항목), 409(같은 이름, 30개)는 다른 탭에서 목록이 바뀌었을 수 있다. 목록을 새로 받아 온다
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      // 계정이 바뀐 경우에는 App이 처리해요. 다른 탭에서 항목을 바꿨을 가능성이 있는 경우에는
      // 숫자 하나를 올려 목록을 새로 읽는 useEffect가 실행되게 해요.
      setReloadKey((n) => n + 1)
    }
    return false
  }

  // 새 항목 입력 폼의 제출이에요. 저장에 실패하면 작성한 글을 유지해 다시 시도할 수 있게 해요.
  async function addItem(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (category === undefined || locked) {
      return
    }
    const title = newTitle.trim()
    const ok = await change('POST', `/api/recommend/categories/${category.id}/items`, { title: newTitle }, `'${title}' 항목을 더했어요.`)
    if (ok) {
      setNewTitle('')
    }
  }

  // 지울 항목은 주소의 번호만으로 정해요. 본문이 없어서 undefined를 넣어요.
  // 추천 목록에서 지운다고 그 제목으로 이미 저장한 일정을 지우는 요청은 보내지 않아요.
  async function removeItem(item: RecommendItem) {
    await change('DELETE', `/api/recommend/items/${item.id}`, undefined, `'${item.title}' 항목을 지웠어요.`)
  }

  // 아래 화면 표현을 JSX라고 해요. 중괄호 안의 값에 따라 실제로 그릴 부분을 골라요.
  // 목록을 고르면 onChange로 chooseCategory, 돌리기는 onClick으로 startSpin을 호출해요.
  // 추천을 일정에 넣는 폼과 새 항목 추가 폼은 각각 다른 onSubmit을 써요.
  return (
    <>
      <div className="page-head">
        <h1>추천</h1>
      </div>
      <p className="sub">고르기 어려울 때 돌려 보세요. 목록은 내 상황에 맞춰 준비했고, 아래에서 마음대로 고칠 수 있어요.</p>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}
      {data !== null && data.categories.length === 0 && <p className="sub">추천 목록이 아직 준비되지 않았어요.</p>}

      {data !== null && category !== undefined && (
        <div className="recommend">
          <section className="panel" aria-labelledby="roulette-title">
            <h2 id="roulette-title">무엇을 고를까요?</h2>
            <div className="segmented" role="radiogroup" aria-label="추천 목록">
              {data.categories.map((c) => (
                <label key={c.id} className={c.id === category.id ? 'segment on' : 'segment'}>
                  <input
                    type="radio"
                    name="recommend-category"
                    value={c.id}
                    checked={c.id === category.id}
                    disabled={locked}
                    onChange={() => chooseCategory(c.id)}
                  />
                  {c.name}
                </label>
              ))}
            </div>

            {/* 룰렛 창. 도는 동안 바뀌는 글자는 화면 읽기 프로그램에 읽히지 않게 하고, 멈춘 결과만 아래 status 로 알린다 */}
            <div className={spinning ? 'roulette-window spinning' : 'roulette-window'} aria-hidden={spinning ? true : undefined}>
              {shown === null ? (
                <span className="roulette-placeholder">
                  {category.items.length === 0 ? '목록이 비어 있어요. 아래에서 항목을 더해 주세요.' : '"돌리기"를 눌러 보세요'}
                </span>
              ) : (
                <span key={shown.tick} className={spinning ? 'roulette-text tick' : 'roulette-text landed'}>
                  {shown.text}
                </span>
              )}
            </div>
            <p className="visually-hidden" role="status">
              {picked !== null ? `추천: ${picked.title}` : ''}
            </p>

            <button
              type="button"
              className="btn-primary roulette-button"
              disabled={locked || category.items.length === 0}
              onClick={startSpin}
            >
              {spinning ? '돌리는 중...' : picked !== null ? '다시 돌리기' : '돌리기'}
            </button>

            {picked !== null && !spinning && (
              <form className="today-form" onSubmit={addToToday} noValidate>
                <h3>오늘 일정에 넣기</h3>
                <p className="sub small">
                  날짜는 누르는 날(오늘, 한국 시간)이고, 제목은 고른 글자 그대로예요. 끝나는 시각이 시작보다 이르면 다음 날에 끝나요.
                </p>
                <div className="time-row">
                  <label>
                    시작
                    <input type="time" value={startTime} disabled={busy} onChange={(event) => setStartTime(event.target.value)} />
                  </label>
                  <label>
                    끝 (없어도 돼요)
                    <input type="time" value={endTime} disabled={busy} onChange={(event) => setEndTime(event.target.value)} />
                  </label>
                </div>
                <PrivateCheck value={privateToMe} onChange={setPrivateToMe} disabled={busy} />
                {todayError !== '' && (
                  <p className="error" role="alert">
                    {todayError}
                  </p>
                )}
                <p className="status" role="status">
                  {todayStatus}
                </p>
                <button type="submit" className="btn-primary" disabled={busy}>
                  오늘 일정에 넣기
                </button>
              </form>
            )}
          </section>

          <section className="panel" aria-labelledby="pick-list-title">
            <h2 id="pick-list-title">
              {category.name} 목록{' '}
              <span className="sub small">
                {category.items.length} / {data.itemLimit}
              </span>
            </h2>
            {category.items.length === 0 && <p className="sub small">항목이 없어요. 아래에서 더해 주세요.</p>}
            <ul className="pick-list">
              {category.items.map((item) => (
                <li key={item.id}>
                  <span className="pick-title">{item.title}</span>
                  <button
                    type="button"
                    className="text-button danger"
                    aria-label={`${item.title} 지우기`}
                    disabled={locked}
                    onClick={() => removeItem(item)}
                  >
                    지우기
                  </button>
                </li>
              ))}
            </ul>

            {listError !== '' && (
              <p className="error" role="alert">
                {listError}
              </p>
            )}
            <p className="status" role="status">
              {listStatus}
            </p>

            {category.items.length >= data.itemLimit ? (
              <p className="sub small">한 목록에는 {data.itemLimit}개까지 넣을 수 있어요. 더하려면 하나를 지워 주세요.</p>
            ) : (
              <form className="pick-new" onSubmit={addItem} noValidate>
                <label>
                  새 항목 ({data.titleMax}자 이하)
                  <input
                    type="text"
                    value={newTitle}
                    placeholder="예: 마라탕, 30분 산책"
                    disabled={locked}
                    {...letterLimit(newTitle, data.titleMax, setNewTitle)}
                  />
                </label>
                <button type="submit" className="btn-primary" disabled={locked}>
                  더하기
                </button>
              </form>
            )}
          </section>
        </div>
      )}
    </>
  )
}

export default RecommendPage
