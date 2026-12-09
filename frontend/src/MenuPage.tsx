import { useEffect, useState } from 'react'
import { api, type User } from './api'
import GoalsPage from './GoalsPage'
import InterviewPage from './InterviewPage'
import { safeExternalUrl } from './links'
import SettingsPage from './SettingsPage'

type Props = {
  me: User
  onLogout: () => void
  // 설정에서 회원 정보가 바뀌면 App 에 알린다. 바뀐 칸만 보낸다 (id = 그 답의 회원 번호)
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
}

// "단어 학습" 링크가 여는 주소. 화면을 빌드할 때 환경 변수 VITE_VOCA_URL 로 넣는다 (예: frontend/.env.local).
// 저장소에는 주소를 적지 않는다. 값이 없거나 http(s) 주소가 아니면 빈 글자가 되고, 메뉴에 링크가 보이지 않는다
const VOCA_URL = safeExternalUrl(import.meta.env.VITE_VOCA_URL)

// 메뉴: 내 정보, 메뉴 항목(목표, 면접 연습, 단어 학습, 설정), 로그아웃.
// 메뉴 항목을 누르면 이 탭 안에서 그 화면으로 바뀐다 ("단어 학습"만 새 탭으로 다른 사이트를 연다).
// 다른 탭에 갔다 오면 메뉴 첫 화면으로 돌아온다
function MenuPage({ me, onLogout, onMeChange }: Props) {
  // 지금 보고 있는 화면. 'home' = 메뉴 첫 화면
  const [screen, setScreen] = useState<'home' | 'goals' | 'interview' | 'settings'>('home')
  // 상황의 한국어 이름은 설문 목록에서 찾는다 (서버의 Situation 목록이 기준)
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
    return <SettingsPage onMeChange={onMeChange} onBack={() => setScreen('home')} />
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
        {/* 다른 사이트를 새 탭으로 연다. noopener noreferrer: 새 탭이 이 화면을 건드리거나 어디서 왔는지 알지 못하게 한다 */}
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

// 메뉴 항목 오른쪽의 ">" 모양
function ChevronIcon() {
  return (
    <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M9 6l6 6-6 6"></path>
    </svg>
  )
}

export default MenuPage
