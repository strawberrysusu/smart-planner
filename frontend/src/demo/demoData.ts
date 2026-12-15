import type { DemoText } from './demoText'

export type NewEvent = { title: string; date: string; time: string }
export type DemoData = {
  users: { id: number; nickname: string }[]
  teams: { id: number; name: string }[]
  teamMembers: { teamId: number; userId: number }[]
  schedules: (NewEvent & { id: number; userId: number })[]
  currentUserId: number
  titleOptions: string[]
  limit: number
}

export type Table = 'schedules' | 'users' | 'teams' | 'teamMembers'
export type Section = 'data' | 'columns' | 'erd'
type Field = 'scheduleId' | 'userId' | 'teamId' | 'name' | 'nickname' | 'eventName' | 'day' | 'time'
type Column = readonly [name: string, type: string, meaning: Field]

// 표시할 테이블과 열은 고정돼요. 주소에 쓴 값을 쿼리로 보내거나 서버 응답 전체를 렌더링하지 않아요.
export const tables = {
  schedules: {
    name: 'demo_schedules',
    icon: 'event',
    columns: [
      ['id', 'INT', 'scheduleId'], ['user_id', 'INT', 'userId'], ['title', 'VARCHAR(50)', 'eventName'],
      ['schedule_date', 'DATE', 'day'], ['start_time', 'TIME', 'time'],
    ],
  },
  users: { name: 'users', icon: 'person', columns: [['id', 'INT', 'userId'], ['nickname', 'STRING', 'nickname']] },
  teams: { name: 'teams', icon: 'groups', columns: [['id', 'INT', 'teamId'], ['name', 'STRING', 'name']] },
  teamMembers: { name: 'team_members', icon: 'group', columns: [['team_id', 'INT', 'teamId'], ['user_id', 'INT', 'userId']] },
} as const satisfies Record<Table, { name: string; icon: string; columns: readonly Column[] }>

export const tableNames = Object.keys(tables) as Table[]

// 프로젝트의 JPA 엔티티에서 고른 열이에요. 운영 DB를 조회하지 않으며 화살표는 코드에서의 연결을 뜻해요.
type SchemaField = Field | 'signedUp' | 'teamCreated' | 'memberId' | 'joined'
type SchemaColumn = readonly [name: string, type: string, meaning: SchemaField, key?: string]
export const projectTables = {
  schedules: {
    name: 'schedules', entity: 'calendar/Schedule.java',
    columns: [
      ['id', 'BIGINT', 'scheduleId', 'PK'], ['user_id', 'BIGINT', 'userId', 'INDEX → users.id'],
      ['title', 'VARCHAR(50)', 'eventName'], ['schedule_date', 'DATE', 'day'], ['start_time', 'TIME', 'time'],
    ],
  },
  users: {
    name: 'users', entity: 'user/User.java',
    columns: [['id', 'BIGINT', 'userId', 'PK'], ['nickname', 'VARCHAR(255)', 'nickname'], ['created_at', 'DATETIME(6)', 'signedUp']],
  },
  teams: {
    name: 'teams', entity: 'team/Team.java',
    columns: [['id', 'BIGINT', 'teamId', 'PK'], ['name', 'VARCHAR(20)', 'name'], ['created_at', 'DATETIME(6)', 'teamCreated']],
  },
  teamMembers: {
    name: 'team_members', entity: 'team/TeamMember.java',
    columns: [
      ['id', 'BIGINT', 'memberId', 'PK'], ['team_id', 'BIGINT', 'teamId', 'INDEX → teams.id'],
      ['user_id', 'BIGINT', 'userId', 'UNIQUE → users.id'], ['joined_at', 'DATETIME(6)', 'joined'],
    ],
  },
} as const satisfies Record<Table, { name: string; entity: string; columns: readonly SchemaColumn[] }>

// 첫 두 행은 서버가 제공하는 고정 샘플이고 3번부터 실제 시연 DB에 저장돼요.
export const SAMPLE_COUNT = 2

export function readView(hash: string): { table: Table; section: Section } {
  const [name, view] = hash.slice(1).split('/')
  const table = tableNames.find(key => key === name) ?? 'schedules'
  return { table, section: name === 'erd' ? 'erd' : view === 'columns' ? 'columns' : 'data' }
}

export function viewLink(name: Table, section: Section) {
  if (section === 'erd') return '#erd'
  return '#' + name + (section === 'columns' ? '/columns' : '')
}

export type DemoMethod = 'GET' | 'POST' | 'DELETE'
type ErrorKey = keyof Pick<DemoText, 'error' | 'uncertain' | 'expired' | 'conflict' | 'busy' | 'invalid'>

function valid(data: DemoData) {
  return data && Array.isArray(data.users)
    && data.users.every(user => Number.isInteger(user.id) && typeof user.nickname === 'string')
    && data.users.some(user => user.id === data.currentUserId)
    && Array.isArray(data.teams) && data.teams.every(team => Number.isInteger(team.id) && typeof team.name === 'string')
    && Array.isArray(data.teamMembers) && data.teamMembers.every(m => Number.isInteger(m.teamId) && Number.isInteger(m.userId))
    && Array.isArray(data.titleOptions) && data.titleOptions.length > 0 && data.titleOptions.every(title => typeof title === 'string')
    && Array.isArray(data.schedules) && data.schedules.length >= SAMPLE_COUNT
    && data.schedules.every(row => Number.isInteger(row.id) && Number.isInteger(row.userId)
      && typeof row.title === 'string' && typeof row.date === 'string' && typeof row.time === 'string')
    && Number.isInteger(data.limit) && data.limit >= data.schedules.length
}

// 독립된 시연 요청은 로그인 상태나 계정 설정 본인 인증에 영향을 주지 않아요.
export async function requestDemo(method: DemoMethod, signal: AbortSignal, input?: NewEvent):
    Promise<{ data: DemoData } | { error: ErrorKey }> {
  const unknown = method === 'GET' ? 'error' : 'uncertain'
  try {
    const response = await fetch(method === 'POST' ? '/api/demo/schedules' : '/api/demo', {
      method, signal, cache: 'no-store', credentials: 'same-origin',
      headers: { Accept: 'application/json', 'X-Requested-With': 'fetch', ...(input && { 'Content-Type': 'application/json' }) },
      body: input && JSON.stringify(input),
    })
    if (!response.ok) {
      switch (response.status) {
        case 400: return { error: 'invalid' }
        case 409: return { error: 'conflict' }
        case 410: return { error: 'expired' }
        case 429: return { error: 'busy' }
        default: return { error: unknown }
      }
    }
    const data = await response.json() as DemoData
    if (!valid(data)) return { error: unknown }
    // 서버가 돌려준 최종 목록이 요청과 맞을 때만 저장·초기화 성공을 표시해요.
    if (method === 'POST') {
      const row = data.schedules.at(-1)!
      if (!input || row.id <= SAMPLE_COUNT || row.userId !== data.currentUserId
        || row.title !== input.title || row.date !== input.date || row.time !== input.time) return { error: 'uncertain' }
    }
    if (method === 'DELETE' && data.schedules.length !== SAMPLE_COUNT) return { error: 'uncertain' }
    return { data }
  } catch {
    return { error: unknown }
  }
}
