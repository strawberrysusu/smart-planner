// 이 파일 한눈에 보기: links.ts
// ==========================================================================
// [단어 학습 메뉴가 보일 때와 안 보일 때]
// PlannerApp이 빌드 설정에서 읽은 값을 여기로 보내요. 확인을 통과한 주소는 SidebarContent가
// 새 탭에서 열 수 있는 링크로 그려요. 예전 메뉴인 MenuPage에도 같은 도구가 쓰여요.
// 예를 들어 ' https://example.org '는 'https://example.org/'가 되고, 빈칸이나
// 'example.org'는 빈 글자('')가 돼요. 빈 글자면 메뉴에서 그 항목을 숨겨요.
//
// 주소 형식과 통신 방식만 확인해요. 실제로 접속 가능한지, 운영자가 누구인지 확인하는 코드는 없어요.
// ==========================================================================

// 화면 밖으로 나가는 주소를 검사하는 도구 (tests/links.test.ts).
// 메뉴의 "단어 학습" 링크는 빌드할 때 넣는 환경 변수(VITE_VOCA_URL)의 주소를 쓴다.
// 그 값이 http:// 나 https:// 로 시작하는 올바른 주소일 때만 그 주소를 돌려주고, 아니면(비었거나 이상하면) 빈 글자를 돌려준다.
// 빈 글자면 메뉴에 링크를 그리지 않는다. "javascript:" 같은 주소가 잘못 들어가도 링크가 되지 않는다
// raw는 아직 확인하지 않은 값이에요. unknown으로 받아 종류를 살펴본 뒤 문자열 도구를 써요.
export function safeExternalUrl(raw: unknown) {
  // typeof가 string이 아니면 바로 멈춰요. 글자일 때만 trim()으로 양끝 공백을 없애 봐요.
  if (typeof raw !== 'string' || raw.trim() === '') {
    return ''
  }
  // new URL이 주소를 해석하다 실패하면 예외가 생겨요. try에서 시도하고 catch에서 빈 글자를
  // 돌려주면 잘못된 설정 하나 때문에 달력 화면 전체가 열리지 않는 일을 막을 수 있어요.
  try {
    const url = new URL(raw.trim())
    // protocol은 주소 맨 앞의 'https:' 같은 부분이에요. 조건 ? A : B에서 조건이 참이면
    // 정리된 주소(url.href), 거짓이면 빈 글자가 결과예요.
    return url.protocol === 'https:' || url.protocol === 'http:' ? url.href : ''
  } catch {
    return ''
  }
}
