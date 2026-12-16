import { useEffect, useState } from 'react'
import { api, type User } from './api'
import GoalsPage from './GoalsPage'
import InterviewPage from './InterviewPage'
import { safeExternalUrl } from './links'
import SettingsPage from './SettingsPage'

type Props = {
  me: User
  onLogout: () => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
}

const VOCA_URL = safeExternalUrl(import.meta.env.VITE_VOCA_URL)

function MenuPage({ me, onLogout, onMeChange }: Props) {
  const [screen, setScreen] = useState<'home' | 'goals' | 'interview' | 'settings'>('home')
  const [situationName, setSituationName] = useState('')

  useEffect(() => {
    let cancelled = false
    async function load() {
      const result = await api<{ situations: { code: string; name: string }[] }>('GET', '/api/survey/options')
      if (cancelled || !result.ok || result.data === null) {
        return
      }
      const found = result.data.situations.find((s) => s.code === me.situation)
      setSituationName(found ? found.name : '')
    }
    load()
    return () => {
      cancelled = true
    }
  }, [me.situation])

  if (screen === 'settings') {
    return <SettingsPage onLogout={onLogout} vocaUrl={VOCA_URL} onMeChange={onMeChange} onBack={() => setScreen('home')} />
  }
  if (screen === 'interview') {
    return <InterviewPage onBack={() => setScreen('home')} />
  }
  if (screen === 'goals') {
    return <GoalsPage onBack={() => setScreen('home')} />
  }

  return (
    <>
      <div className="page-head">
        <h1>메뉴</h1>
      </div>

      <section className="panel" aria-labelledby="me-title">
        <h2 id="me-title">내 정보</h2>
        <dl className="info">
          <dt>닉네임</dt>
          <dd>{me.nickname}</dd>
          <dt>이메일</dt>
          <dd>{me.email}</dd>
          <dt>상황</dt>
          <dd>{situationName}</dd>
          <dt>쓰는 방식</dt>
          <dd>{me.useType === 'TEAM' ? '팀과 같이 쓰기' : '혼자 쓰기'}</dd>
        </dl>
      </section>

      <nav className="panel menu-list" aria-label="메뉴 항목">
        <button type="button" className="menu-item" onClick={() => setScreen('goals')}>
          <span>
            <span className="menu-item-name">목표</span>
            <span className="sub small">이루고 싶은 것과 날짜, 며칠 남았는지 (D-day)</span>
          </span>
          <ChevronIcon />
        </button>
        <button type="button" className="menu-item" onClick={() => setScreen('interview')}>
          <span>
            <span className="menu-item-name">면접 연습</span>
            <span className="sub small">질문마다 시간을 재며 말해 보고, 답을 적어 두기</span>
          </span>
          <ChevronIcon />
        </button>
        {VOCA_URL !== '' && (
          <a className="menu-item" href={VOCA_URL} target="_blank" rel="noopener noreferrer">
            <span>
              <span className="menu-item-name">단어 학습</span>
              <span className="sub small">영어 단어 외우기 사이트를 새 탭으로 열어요</span>
            </span>
            <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M14 5h5v5M19 5l-8 8M18 14v4a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h4"></path>
            </svg>
          </a>
        )}
        <button type="button" className="menu-item" onClick={() => setScreen('settings')}>
          <span>
            <span className="menu-item-name">설정</span>
            <span className="sub small">닉네임, 비밀번호, 상황, 라벨, 이메일 알림</span>
          </span>
          <ChevronIcon />
        </button>
      </nav>

      <button type="button" className="btn-secondary logout" onClick={onLogout}>
        로그아웃
      </button>
    </>
  )
}

function ChevronIcon() {
  return (
    <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M9 6l6 6-6 6"></path>
    </svg>
  )
}

export default MenuPage
