// 화면 밖으로 나가는 주소를 검사하는 도구 (tests/links.test.ts).
// 메뉴의 "단어 학습" 링크는 빌드할 때 넣는 환경 변수(VITE_VOCA_URL)의 주소를 쓴다.
// 그 값이 http:// 나 https:// 로 시작하는 올바른 주소일 때만 그 주소를 돌려주고, 아니면(비었거나 이상하면) 빈 글자를 돌려준다.
// 빈 글자면 메뉴에 링크를 그리지 않는다. "javascript:" 같은 주소가 잘못 들어가도 링크가 되지 않는다
export function safeExternalUrl(raw: unknown) {
  if (typeof raw !== 'string' || raw.trim() === '') {
    return ''
  }
  try {
    const url = new URL(raw.trim())
    return url.protocol === 'https:' || url.protocol === 'http:' ? url.href : ''
  } catch {
    return ''
  }
}
