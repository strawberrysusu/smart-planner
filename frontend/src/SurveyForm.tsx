import { useEffect, useState } from 'react'
import { api, isStale, type User } from './api'
import { colorOf } from './labelColors'
import { GooglePairButton, ScheduleAccountHelp } from './ui/components/ScheduleAccountHelp'
import { tr, trPreset } from './i18n'

type SituationOption = {
  code: string
  name: string
  labels: { name: string; color: string }[]
}

type Props = {
  email: string
  googleLogin?: boolean
  onDone: (user: User) => void
  onAlreadyDone: () => void
  onLogout: () => void
}

function SurveyForm({ email, googleLogin, onDone, onAlreadyDone, onLogout }: Props) {
  const [options, setOptions] = useState<SituationOption[] | null>(null)
  const [situation, setSituation] = useState('')
  const [useType, setUseType] = useState('')
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)

  useEffect(() => {
    let cancelled = false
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
    if (situation === '' || useType === '') {
      setError(tr('상황과 쓰는 방식을 골라 주세요.'))
      return
    }

    setSending(true)
    setError('')
    const result = await api<User>('POST', '/api/survey', { situation, useType })
    setSending(false)

    if (result.ok && result.data !== null) {
      onDone(result.data)
    } else {
      setError(result.message)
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
                  {tr('다음 화면에서 팀을 만들거나 초대 코드로 들어가요. 팀원에게 날짜 라벨과 공개 일정의 제목·시간·주소·회의 링크 등이 보여요.')}
                </span>
              </span>
            </label>
          </div>
        </fieldset>

        {error !== '' && (
          <p className="error" role="alert">
            {error}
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
