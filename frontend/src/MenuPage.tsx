import { useEffect, useState } from 'react'
import { api, type User } from './api'

type Props = {
  me: User
  onLogout: () => void
}

// 메뉴: 내 정보와 로그아웃
function MenuPage({ me, onLogout }: Props) {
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
        <button type="button" className="btn-secondary" onClick={onLogout}>
          로그아웃
        </button>
      </section>
    </>
  )
}

export default MenuPage
