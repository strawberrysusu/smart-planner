// 이 파일 한눈에 보기: requestIds.ts
// ==========================================================================
// [저장을 눌렀는데 인터넷이 끊겼어요]
// '15시 치과'를 서버가 저장하고도 응답만 사라질 수 있어요. 사용자가 재시도할 때 첫 요청의
// 번호를 함께 보내면 서버가 이미 처리한 요청인지 구분할 수 있어요. 이 번호는 일정의 DB 번호와
// 다르게 저장하기 전에 브라우저가 정해요. 하나의 저장 시도를 구분할 때 쓰는 값이에요.
//
// [연결된 화면]
// PlannerApp의 새 일정과 RecommendPage의 '오늘 일정에 넣기'는 pendingRequest를 불러요.
// 마지막 시도를 기억할 책임은 화면에 있어요. 이전 값을 버렸거나 화면을 새로 열어 null을
// 넘기면 같은 내용이라도 새 요청 번호를 만들어요.
// ==========================================================================

// "일정 추가" 한 번에 붙이는 요청 번호를 만든다. npm test 로 확인한다 (tests/requestIds.test.ts).
// 서버는 같은 회원이 같은 번호로 다시 보내면 새 일정을 만들지 않고 먼저 만든 일정을 돌려준다 (독립 리뷰 C3).
// 그래서 답을 받지 못해 다시 누를 때는 같은 번호를, 내용을 바꿔서 보낼 때는 새 번호를 쓴다 (pendingRequest)

// 무작위 번호 (예: "3f2b8c1e-...", 36자). https 나 127.0.0.1 에서는 브라우저의 crypto.randomUUID 를 쓰고,
// 그것이 없는 곳(같은 와이파이의 휴대폰에서 http 로 열 때)은 crypto.getRandomValues 로 같은 모양을 만든다
export function newRequestId(): string {
  // globalThis.crypto는 브라우저 등이 제공하는 난수 도구예요. c?.randomUUID에서 ?.는
  // c가 없을 때 값을 읽다 멈추는 오류를 피하게 해요. 함수가 있으면 바로 그 결과를 써요.
  const c = globalThis.crypto
  if (typeof c?.randomUUID === 'function') {
    return c.randomUUID()
  }
  // randomUUID만 없는 환경에서는 getRandomValues로 16바이트를 채워요.
  // Uint8Array의 각 칸에는 0~255의 정수가 들어가요. 16칸이면 128비트예요.
  const bytes = new Uint8Array(16)
  c.getRandomValues(bytes)
  // UUID 형식에 맞춰 두 칸의 일부 비트만 정해요. &는 남길 자리를 고르고 |는 필요한 자리를 켜요.
  // 예를 들어 7번째 칸(bytes[6])은 앞 절반을 4로 만들고 뒤 절반의 무작위 값은 보존해요.
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  // map은 각 숫자를 16진수 두 자리로 바꿔요. 예를 들어 10은 '0a'예요. join으로 붙인 뒤
  // slice로 8·4·4·4·12자리씩 나눠 사이에 붙임표를 넣으면 36자짜리 번호가 돼요.
  const hex = [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

// 아직 성공을 확인하지 못한 "일정 추가": 보낸 요청 번호와 그때 보낸 내용
// <T>는 보낼 내용의 모양을 사용하는 쪽에서 정할 수 있게 해요. 제목과 날짜가 들어 있는
// 일정을 넘겼다면 sent에도 그 일정 모양이 그대로 들어가야 해요.
export type PendingRequest<T> = { requestId: string; sent: T }

// 이번에 보낼 요청 번호. 앞서 보냈는데 답을 받지 못한 것과 내용이 똑같으면 그 번호를 다시 쓰고, 아니면 새 번호
export function pendingRequest<T>(previous: PendingRequest<T> | null, values: T): PendingRequest<T> {
  // 이전에 보낸 값이 있고(&&) 내용까지 같을 때만 기존 번호를 돌려줘요.
  // '15시 치과'를 '16시 치과'로 고쳐 보내면 새 번호예요.
  if (previous !== null && sameValues(previous.sent, values)) {
    return previous
  }
  return { requestId: newRequestId(), sent: values }
}

// 두 값을 JSON 글로 바꾼 결과를 비교해요. ===는 그 글이 정확히 같아야 참이에요.
// 같은 이름과 값이 있어도 속성을 넣은 순서가 다르면 결과가 다를 수 있어요.
function sameValues(a: unknown, b: unknown) {
  return JSON.stringify(a) === JSON.stringify(b)
}
