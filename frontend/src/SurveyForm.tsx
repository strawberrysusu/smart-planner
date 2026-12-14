// 이 파일 한눈에 보기: SurveyForm.tsx
//
// 처음 로그인한 사람에게 상황과 사용 방식을 받아요. 두 가지를 저장하면 App이 PlannerApp을 열어요.
// 서버는 survey/SurveyController에서 주소를 받고 SurveyService가 선택한 상황에 맞는 기본 자료를 준비해요.
// 두 번의 통신을 나눠 보세요. GET은 선택지 읽기, POST는 내가 고른 두 값 저장이에요.
// 예를 들어 화면에 보이는 설명과 라벨 이름은 선택을 돕는 글이고, 서버에 보낼 값은 situation과 useType 코드예요.

import { useEffect, useState } from 'react'
import { api, isStale, type User } from './api'
import { colorOf } from './labelColors'
import { GooglePairButton, ScheduleAccountHelp } from './ui/components/ScheduleAccountHelp'
import { tr, trPreset } from './i18n'

// 서버가 주는 상황 하나와 그 상황의 기본 라벨
type SituationOption = {
  code: string
  name: string
  labels: { name: string; color: string }[]
}

type Props = {
  email: string
  googleLogin?: boolean
  onDone: (user: User) => void // 설문을 저장하면 부른다
  onAlreadyDone: () => void // 다른 탭에서 이미 설문을 마쳤을 때(409) 부른다. App 이 회원 정보를 다시 받아 설문 화면을 닫는다
  onLogout: () => void // "로그아웃" 버튼
}

// 처음 로그인했을 때 한 번 보이는 설문. 상황과 쓰는 방식을 고른다.
// 설문을 마치기 전에도 로그아웃할 수 있다 (여럿이 쓰는 PC 에서 잘못 로그인했을 때. 독립 리뷰 A7)
function SurveyForm({ email, googleLogin, onDone, onAlreadyDone, onLogout }: Props) {
  // SituationOption[]은 여러 선택지를 순서대로 담은 배열이에요. null은 아직 목록을 받지 못한 상태예요.
  // 배열을 받으면 JSX의 map이 각 원소를 선택지 하나씩으로 바꿔요. checked는 지금 고른 코드와 일치하는지 봐요.
  const [options, setOptions] = useState<SituationOption[] | null>(null)
  const [situation, setSituation] = useState('')
  const [useType, setUseType] = useState('')
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)

  // 화면이 뜨면 상황 목록을 서버에서 받아 온다
  useEffect(() => {
    let cancelled = false
    // 함수를 이렇게 정의하는 것과 실행하는 것은 달라요. 아래의 load()가 실제 시작점이에요.
    // 응답이 도착하기 전에 다른 화면으로 이동했다면 cancelled가 true가 되어 뒤늦은 값으로 화면을 바꾸지 않아요.
    async function load() {
      const result = await api<{ situations: SituationOption[] }>('GET', '/api/survey/options')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setOptions(result.data.situations)
      } else {
        setError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [])

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    // ===는 같은지, ||는 둘 중 하나라도 그런지 확인해요. 한쪽이라도 빈 문자열이면 저장 요청을 보내지 않아요.
    if (situation === '' || useType === '') {
      setError(tr('상황과 쓰는 방식을 골라 주세요.'))
      return
    }

    setSending(true)
    setError('')
    const result = await api<User>('POST', '/api/survey', { situation, useType })
    setSending(false)

    if (result.ok && result.data !== null) {
// 설문 완료 정보가 든 회원을 부모에게 넘겨요. App에서 me.situation과 me.useType이 모두 채워진 걸 확인해요.
      onDone(result.data)
    } else {
      setError(result.message)
      // 409 = 다른 탭에서 이미 설문을 마쳤다. 설문은 한 번만이라 저장되지 않았다. 지금 회원 정보를 다시 받아 설문 화면을 닫는다
      if (isStale(result, [409])) {
        onAlreadyDone()
      }
    }
  }

  return (
    <main className="survey">
      <h1>{tr('처음 한 번만 물어볼게요')}</h1>
      <p className="sub">{tr('고른 상황에 맞춰 달력에 채울 라벨이 달라져요.')}</p>

      {googleLogin && <div className="google-survey-link">
        <p>{tr('네이버 등 다른 이메일로 이미 가입했다면 설문을 작성하지 않고 기존 일정을 열 수 있어요.')}</p>
        <GooglePairButton email={email} disabled={sending} />
      </div>}
      <ScheduleAccountHelp email={email} onLogout={onLogout} disabled={sending} />

      <form onSubmit={submit} noValidate>
        {/* 보내는 동안에는 고르기를 잠근다. 예전에는 "혼자"를 보낸 뒤 "팀"을 누를 수 있어서, 저장은 혼자인데 화면은 팀으로 보였다 (Codex 3차 5번) */}
        <fieldset disabled={sending}>
          <legend>{tr('지금 어떤 상황이에요?')}</legend>
          {options === null && error === '' && <p className="sub">{tr('불러오는 중...')}</p>}
          <div className="choices">
            {options?.map((option) => (
              <label key={option.code} className={situation === option.code ? 'choice on' : 'choice'}>
                <input
                  type="radio"
                  name="situation"
                  value={option.code}
                  checked={situation === option.code}
                  onChange={() => setSituation(option.code)}
                />
                <span className="choice-body">
                  <span className="choice-name">{trPreset(option.name)}</span>
                  <span className="choice-labels">
                    {option.labels.map((label) => {
                      const color = colorOf(label.color)
                      return (
                        <span key={label.name} className="mini-tag" style={{ background: color.bg, color: color.fg }}>
                          {trPreset(label.name)}
                        </span>
                      )
                    })}
                  </span>
                </span>
              </label>
            ))}
          </div>
        </fieldset>

        <fieldset disabled={sending}>
          <legend>{tr('어떻게 쓸 거예요?')}</legend>
          <div className="choices two">
            <label className={useType === 'SOLO' ? 'choice on' : 'choice'}>
              <input
                type="radio"
                name="useType"
                value="SOLO"
                checked={useType === 'SOLO'}
                onChange={() => setUseType('SOLO')}
              />
              <span className="choice-body">
                <span className="choice-name">{tr('혼자 쓰기')}</span>
                <span className="sub small">{tr('내 달력만 써요.')}</span>
              </span>
            </label>
            <label className={useType === 'TEAM' ? 'choice on' : 'choice'}>
              <input
                type="radio"
                name="useType"
                value="TEAM"
                checked={useType === 'TEAM'}
                onChange={() => setUseType('TEAM')}
              />
              <span className="choice-body">
                <span className="choice-name">{tr('팀과 같이 쓰기')}</span>
                <span className="sub small">
                  {tr('다음 화면에서 팀을 만들거나 초대 코드로 들어가요. 팀원끼리 라벨과 일정(제목·시간)을 같이 봐요.')}
                </span>
              </span>
            </label>
          </div>
        </fieldset>

        {error !== '' && (
          <p className="error" role="alert">
            {error}
            {/* 상황 목록을 못 받아 왔으면 고를 것이 없으므로 새로고침을 권한다 */}
            {options === null && tr(' 잠시 뒤 새로고침해 주세요.')}
          </p>
        )}

        <button type="submit" className="btn-primary" disabled={sending || options === null}>
          {sending ? tr('저장하는 중...') : tr('시작하기')}
        </button>
      </form>

      <button type="button" className="btn-secondary logout" disabled={sending} onClick={onLogout}>
        {tr('로그아웃')}
      </button>
    </main>
  )
}

export default SurveyForm
