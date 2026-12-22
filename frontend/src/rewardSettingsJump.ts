// 이슬 팝업의 '목표 이슬 변경'을 누르면 설정의 라벨 관리(라벨마다 완료 보상 이슬 수를 정하는 곳)로 바로 내려가요.
// 설정 화면은 라벨을 서버에서 받은 뒤 라벨 관리를 그리므로, 부탁을 잠시 기억해 뒀다가 그 칸이 처음 그려질 때 써요.
const WAIT_MS = 5 * 60 * 1000
let requestedAt = 0

export function requestRewardSettingsJump() {
  requestedAt = Date.now()
}

export function cancelRewardSettingsJump() {
  requestedAt = 0
}

// 부탁이 남아 있으면 한 번만 true를 돌려주고 지워요
export function takeRewardSettingsJump() {
  const asked = requestedAt > 0 && Date.now() - requestedAt < WAIT_MS
  requestedAt = 0
  return asked
}
