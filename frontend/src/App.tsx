import { useState } from 'react'
import './App.css'

function App() {
  // 화면에 보여 줄 글자를 담는 칸. 처음에는 안내 문장이 들어 있다
  const [message, setMessage] = useState('아직 서버에 물어보지 않았습니다.')

  // 버튼을 누르면 실행된다
  async function askServer() {
    try {
      // 서버에 /api/hello 를 요청하고 답이 올 때까지 기다린다
      const response = await fetch('/api/hello')

      // 서버가 "정상"이 아닌 답을 보냈으면 그 사실을 보여 주고 끝낸다
      if (!response.ok) {
        setMessage(`서버가 정상 답을 주지 않았습니다. (상태 코드 ${response.status})`)
        return
      }

      // 답으로 온 {"message":"..."} 에서 message 칸의 글자를 꺼내 화면에 넣는다
      const data = await response.json()
      setMessage(data.message)
    } catch {
      // 요청 자체가 실패한 경우 (화면 서버가 꺼졌을 때 등)
      setMessage('서버에 연결하지 못했습니다.')
    }
  }

  return (
    <main className="hello">
      <h1>스마트 플래너</h1>
      <button type="button" onClick={askServer}>
        서버에 인사하기
      </button>
      <p className="answer">{message}</p>
    </main>
  )
}

export default App
