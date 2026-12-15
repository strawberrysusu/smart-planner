import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { normalizePlannerEntry } from './plannerLocation'
import { continueVocaLogin, isVocaReturn } from './vocaLogin'
import { currentLanguage, tr } from './i18n'
import { loadLanguage } from './languagePacks'

normalizePlannerEntry()
const root = createRoot(document.getElementById('root')!)
void start()

async function start() {
  const language = currentLanguage()
  document.documentElement.lang = language
  try {
    await loadLanguage(language)
    if (location.pathname === '/demo' || location.pathname === '/demo/') {
      const { default: DemoPage } = await import('./demo/DemoPage')
      root.render(<StrictMode><DemoPage /></StrictMode>)
      return
    }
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
    root.render(<StrictMode><App /></StrictMode>)
  }
}
