// 이 파일 한눈에 보기: MenuPage.tsx
// ==========================================================================
// [예전 메뉴 화면이에요]
// 현재 로그인 뒤 보이는 메뉴를 따라가려면 App.tsx → PlannerApp.tsx → ui/components/SidebarContent.tsx
// 순서로 읽어요. 현재도 목표, 면접, 설정 기능은 아래에서 가져오는 화면들을 사용하지만
// PlannerApp이 직접 열어요. 이 파일의 버튼 글자만 바꿔서는 현재 메뉴가 바뀌지 않아요.
//
// [여기서 배울 수 있는 React의 동작]
// 한 화면을 그리는 함수가 컴포넌트예요. 메뉴에서 '목표'를 누르면 setScreen('goals')가
// 표시할 화면의 이름을 바꿔요. React가 이 함수를 다시 실행할 때 중간의 if가 목표 화면을
// 돌려줘요. 아래의 메뉴 목록까지 내려가지 않아요.
// ==========================================================================

// import로 React 도구와 다른 화면을 가져와요. type User는 회원 데이터의 모양을 검사할 때만 써요.
import { useEffect, useState } from 'react'
import { api, type User } from './api'
import GoalsPage from './GoalsPage'
import InterviewPage from './InterviewPage'
import { safeExternalUrl } from './links'
import SettingsPage from './SettingsPage'

// Props는 위에서 넘겨주는 재료예요. me는 현재 회원 정보, onLogout은 눌렀을 때 부를 함수예요.
type Props = {
  me: User
  onLogout: () => void
  // 설정에서 회원 정보가 바뀌면 App 에 알린다. 바뀐 칸만 보낸다 (id = 그 답의 회원 번호)
  // Pick은 회원 정보에서 세 칸만 골라요. Partial은 그중 일부만 보내도 된다는 뜻이에요.
  // 예를 들어 닉네임만 바뀌면 회원 번호와 { nickname: '라떼' }만 넘길 수 있어요.
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
}

// "단어 학습" 링크가 여는 주소. 화면을 빌드할 때 환경 변수 VITE_VOCA_URL 로 넣는다 (예: frontend/.env.local).
// 저장소에는 주소를 적지 않는다. 값이 없거나 http(s) 주소가 아니면 빈 글자가 되고, 메뉴에 링크가 보이지 않는다
// import.meta.env로 빌드할 때 넣은 주소를 꺼내요. links.ts가 잘못된 형식을 걸러요.
const VOCA_URL = safeExternalUrl(import.meta.env.VITE_VOCA_URL)

// 메뉴: 내 정보, 메뉴 항목(목표, 면접 연습, 단어 학습, 설정), 로그아웃.
// 메뉴 항목을 누르면 이 탭 안에서 그 화면으로 바뀐다 ("단어 학습"만 새 탭으로 다른 사이트를 연다).
// 이 컴포넌트를 새로 만들 때마다 메뉴 첫 화면인 home에서 시작해요.
function MenuPage({ me, onLogout, onMeChange }: Props) {
  // 지금 보고 있는 화면. 'home' = 메뉴 첫 화면
  // useState는 처음에 'home'을 기억해요. 왼쪽 screen으로 현재 값을 읽고 setScreen으로 바꿔요.
  // |로 이은 네 이름은 고를 수 있는 값들이에요. 없는 화면 이름을 적으면 TypeScript가 알려 줘요.
  const [screen, setScreen] = useState<'home' | 'goals' | 'interview' | 'settings'>('home')
  // 상황의 한국어 이름은 설문 목록에서 찾는다 (서버의 Situation 목록이 기준)
  const [situationName, setSituationName] = useState('')

  // useEffect는 화면이 표시된 뒤에 할 일을 등록해요. 끝의 [me.situation] 때문에 상황 값이
  // 바뀔 때 다시 불러와요. 한국어 이름을 얻지 못하더라도 메뉴의 다른 항목은 그대로 쓸 수 있어요.
  useEffect(() => {
    let cancelled = false
    async function load() {
      // async 함수 안에서 await로 서버의 답을 기다려요. GET은 설문 보기 목록을 읽겠다는 요청이에요.
      // 꺾쇠 안에는 code와 name이 있는 항목을 여러 개 받는다고 적어 둬요.
      const result = await api<{ situations: { code: string; name: string }[] }>('GET', '/api/survey/options')
      if (cancelled || !result.ok || result.data === null) {
        return
      }
      // find는 회원의 상황 코드와 같은 첫 항목을 찾아요. 못 찾으면 빈 글자를 보여 줘요.
      const found = result.data.situations.find((s) => s.code === me.situation)
      setSituationName(found ? found.name : '')
    }
    load()
    // 이 함수는 화면이 사라지거나 상황이 바뀔 때 실행돼요. 늦게 도착한 이전 답을 무시하게 해요.
    return () => {
      cancelled = true
    }
  }, [me.situation])

  // 다른 화면을 열었으면 그 화면이 먼저 return돼요. onBack에는 나중에 실행할 함수를 넘겨요.
  // 예를 들어 목표에서 뒤로 가기를 눌러야 setScreen('home')이 실행돼요.
  if (screen === 'settings') {
    return <SettingsPage onLogout={onLogout} vocaUrl={VOCA_URL} onMeChange={onMeChange} onBack={() => setScreen('home')} />
  }
  if (screen === 'interview') {
    return <InterviewPage onBack={() => setScreen('home')} />
  }
  if (screen === 'goals') {
    return <GoalsPage onBack={() => setScreen('home')} />
  }

  // 아래는 JSX예요. HTML처럼 생긴 화면 안에 {me.nickname}처럼 자바스크립트 값을 끼울 수 있어요.
  // <>와 </>는 내 정보, 메뉴, 로그아웃 버튼을 한 묶음으로 돌려주게 해요.
  // onClick에는 클릭했을 때 실행할 함수를 지정해요. {조건 && (...)}는 조건이 참일 때만 그려요.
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
// 여러 버튼에서 <ChevronIcon />으로 재사용해요. svg는 선으로 그림을 그리는 방식이고
// 화살표는 버튼 글자를 꾸미므로 aria-hidden으로 화면 읽기 프로그램의 중복 안내를 막아요.
function ChevronIcon() {
  return (
    <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M9 6l6 6-6 6"></path>
    </svg>
  )
}

export default MenuPage
