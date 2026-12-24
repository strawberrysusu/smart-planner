import type { MyTeam, TeamBrief } from './types'

// 마지막에 본 팀을 계정마다 기억한다. 다른 탭에서 팀을 바꿔도 이 탭의 팀은 그대로 두려고 메모리를 먼저 본다.
const chosen = new Map<number, number | null>()
const keyOf = (userId: number) => `planner-team:${userId}`

export function rememberedTeam(userId: number): number | null {
  const mine = chosen.get(userId)
  if (mine !== undefined) return mine
  try {
    const saved = Number(localStorage.getItem(keyOf(userId)))
    return Number.isSafeInteger(saved) && saved > 0 ? saved : null
  } catch {
    return null
  }
}

export function rememberTeam(userId: number, teamId: number | null) {
  chosen.set(userId, teamId)
  try {
    if (teamId === null) localStorage.removeItem(keyOf(userId))
    else localStorage.setItem(keyOf(userId), String(teamId))
  } catch {
    // 저장할 수 없는 브라우저에서는 이 창에서만 기억한다.
  }
}

export const myTeamPath = (teamId: number | null | undefined) =>
  teamId ? `/api/teams/me?teamId=${teamId}` : '/api/teams/me'

export const teamsIn = ({ team, teams }: MyTeam): TeamBrief[] =>
  Array.isArray(teams) ? teams : team ? [{ id: team.id, name: team.name, memberCount: team.members?.length ?? 0 }] : []
