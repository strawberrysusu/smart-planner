// 이 파일 한눈에 보기: main.tsx
//
// 처음 사이트를 열 때 브라우저가 실행할 화면 코드의 출발점이에요. index.html의 script에서 이 파일로 와요.
// 브라우저가 화면을 표시하는 첫 단계를 자바의 main처럼 찾아보세요. 서버는 별개로 SmartPlannerApplication에서 켜요.
// .tsx는 데이터의 종류를 적는 TypeScript에 화면 모양을 표현하는 JSX(<App /> 등)를 함께 쓰는 파일이에요.
// import는 이미 작성된 도구를 가져와요. './'는 이 파일이 있는 폴더에서 찾는다는 뜻이에요.
// 이름을 붙이지 않고 index.css만 가져오면 공통 색상·글꼴 같은 규칙이 적용돼요.

import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { ErrorBoundary } from './ErrorBoundary'
import { installErrorDiagnostics } from './errorDiagnostics'
import { installNetworkListeners } from './networkStatus'
import { registerServiceWorker } from './pwa'
import { normalizePlannerEntry } from './plannerLocation'
import { continueVocaLogin, isVocaReturn } from './vocaLogin'
import { currentLanguage, tr } from './i18n'
import { loadLanguage } from './languagePacks'

installErrorDiagnostics()
installNetworkListeners()
if (import.meta.env.PROD) registerServiceWorker()
// index.html 안의 id="root"인 빈 div를 찾아 React가 관리할 자리로 정해요. render는 그 자리에 화면을 그려요.
// getElementById는 못 찾으면 null을 줘요. 여기 붙은 !는 개발자가 해당 칸이 있다고 타입 검사기에 알려 주는 표시예요.
// 실제로 칸을 만들어 주지는 않아요. id를 바꿨다면 양쪽이 같은지 봐야 해요.
// StrictMode는 개발 중 놓치기 쉬운 문제를 찾도록 추가 검사를 해요. 다음 파일 App.tsx의 useEffect 정리도 이때 중요해요.
// 처음 들어온 주소가 '/' 여도 주소창을 /calendar 로 맞춰요. 해시(#voca-start)는 그대로 둬요.
normalizePlannerEntry()
const root = createRoot(document.getElementById('root')!)
void start()

async function start() {
  const language = currentLanguage()
  document.documentElement.lang = language
  try {
    await loadLanguage(language)
  } catch {
    root.render(<main className="card"><button onClick={() => window.location.reload()}>{language === 'ja' ? '再読み込み' : 'Reload'}</button></main>)
    return
  }
  if (isVocaReturn()) {
    root.render(<main className="card" role="status">{tr('단어장으로 이동하고 있어요.')}</main>)
    continueVocaLogin().catch(() => root.render(
      <main className="card">
        <h1>{tr('단어장에 연결하지 못했어요')}</h1>
        <p>{tr('캘린더에 로그인된 계정을 확인하고 설정에서 다시 열어 주세요.')}</p>
        <a href="/">{tr('돌아가기')}</a>
      </main>,
    ))
  } else {
    root.render(<StrictMode><ErrorBoundary scope="app"><App /></ErrorBoundary></StrictMode>)
  }
}
