import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { todayKey } from '../dates'
import { currentLanguage } from '../i18n'
import { PentaskLogo } from '../ui/components/PentaskLogo'
import { demoText, type DemoText } from './demoText'
import {
  projectTables, readView, requestDemo, SAMPLE_COUNT, tableNames, tables, viewLink,
  type DemoData, type DemoMethod, type NewEvent, type Table,
} from './demoData'
import './DemoPage.css'

function Icon({ name }: { name: string }) {
  return <span aria-hidden="true" className="material-symbols-outlined">{name}</span>
}

function useDemo(t: DemoText) {
  const [data, setData] = useState<DemoData | null>(null)
  const [pending, setPending] = useState<DemoMethod | null>('GET')
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [highlight, setHighlight] = useState<number>()
  const active = useRef<AbortController | null>(null)

  const load = useCallback(async (method: DemoMethod, input?: NewEvent, initial = false) => {
    // 연속 클릭과 느린 응답이 다음 화면에 결과를 덮어쓰지 않도록 한 번에 하나만 처리해요.
    if (active.current) return
    const controller = new AbortController()
    active.current = controller
    setPending(method)
    setError('')
    setNotice('')
    setHighlight(undefined)
    const timer = window.setTimeout(() => controller.abort(), 15000)
    const result = await requestDemo(method, controller.signal, input)
    window.clearTimeout(timer)
    if (active.current !== controller) return
    active.current = null
    setPending(null)
    if ('error' in result) {
      // 쓰기 결과가 불확실하면 다시 저장하지 않고 서버에서 목록을 먼저 확인해요.
      if (result.error === 'expired' || result.error === 'uncertain' || result.error === 'conflict') setData(null)
      setError(t[result.error])
      return
    }
    setData(result.data)
    if (method === 'POST') {
      const saved = result.data.schedules.at(-1)!
      setHighlight(saved.id)
      setNotice(t.saved(saved.id))
    } else if (!initial) {
      setNotice(method === 'DELETE' ? t.resetDone : t.refreshed)
    }
  }, [t])

  useEffect(() => {
    // StrictMode의 첫 시험 마운트에서 새 세션이 두 개 생기지 않게 해요.
    let mounted = true
    queueMicrotask(() => { if (mounted) void load('GET', undefined, true) })
    return () => {
      mounted = false
      active.current?.abort()
      active.current = null
    }
  }, [load])
  return { data, pending, error, notice, highlight, load }
}

function ScheduleForm({ t, data, busy, save }: {
  t: DemoText; data: DemoData; busy: boolean; save: (input: NewEvent) => void
}) {
  const account = data.users.find(user => user.id === data.currentUserId)!
  const full = data.schedules.length >= data.limit
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || full) return
    const fields = event.currentTarget.elements
    const value = (name: string) => (fields.namedItem(name) as HTMLInputElement).value
    save({ title: value('title'), date: value('date'), time: value('time') })
  }

  return <form className="demo-form" onSubmit={submit} aria-label={t.save}>
    <p><Icon name="account_circle" />{t.account} <strong>{account.nickname} · #{account.id}</strong></p>
    <fieldset disabled={busy || full}>
      <label>{t.eventName}
        <select name="title" required defaultValue={data.titleOptions[2] ?? data.titleOptions[0]}>
          {data.titleOptions.map(title => <option key={title}>{title}</option>)}
        </select>
      </label>
      <label>{t.day}<input type="date" name="date" defaultValue={todayKey()} min="1900-01-01" max="2999-12-31" required /></label>
      <label>{t.time}<input type="time" name="time" defaultValue="15:00" required /></label>
      <button type="submit" className="demo-add"><Icon name="add" />{t.save}</button>
    </fieldset>
    {full && <p role="status">{t.limit}</p>}
  </form>
}

function Rows({ t, table, data, highlight }: { t: DemoText; table: Table; data: DemoData; highlight?: number }) {
  const fields = tables[table].columns
  const schedules = table === 'schedules'
  const rows = {
    schedules: () => data.schedules.slice().reverse().map(item => [item.id, item.userId, item.title, item.date, item.time]),
    users: () => data.users.map(user => [user.id, user.nickname]),
    teams: () => data.teams.map(team => [team.id, team.name]),
    teamMembers: () => data.teamMembers.map(member => [member.teamId, member.userId]),
  }[table]()

  return <table aria-label={t[table] + ' · ' + t.data}>
    <thead><tr>
      {schedules && <th scope="col">{t.source}</th>}
      {fields.map(([key, , meaning]) => <th scope="col" key={key}>{t[meaning]}<code>{key}</code></th>)}
    </tr></thead>
    <tbody>{rows.map(row => {
      const saved = Number(row[0]) > SAMPLE_COUNT
      return <tr key={table === 'teamMembers' ? row[1] : row[0]}
        className={schedules && row[0] === highlight ? 'demo-new' : undefined}>
        {schedules && <td><span className={saved ? 'demo-tag demo-stored' : 'demo-tag'}>
          {saved ? t.stored : t.sample}
        </span></td>}
        {row.map((value, index) => <td key={fields[index][0]}>{value}</td>)}
      </tr>
    })}</tbody>
  </table>
}

function Columns({ table, t, demo = false }: { table: Table; t: DemoText; demo?: boolean }) {
  const source = demo ? tables[table] : projectTables[table]
  const label = (demo ? t.demoColumns : t.project) + ' · ' + source.name
  return <div className="demo-scroll" tabIndex={0} role="region" aria-label={label}>
    <table aria-label={label}>
      <thead><tr>
        <th scope="col">{t.column}</th><th scope="col">{demo ? t.type : 'MySQL'}</th>
        {!demo && <th scope="col">{t.key}</th>}<th scope="col">{t.meaning}</th>
      </tr></thead>
      <tbody>{source.columns.map(([name, type, meaning, key]) => <tr key={name}>
        <td><code>{name}</code></td><td><code>{type}</code></td>
        {!demo && <td><code>{key ?? '—'}</code></td>}<td>{t[meaning]}</td>
      </tr>)}</tbody>
    </table>
  </div>
}

function Schema({ table, t }: { table: Table; t: DemoText }) {
  const { name, entity } = projectTables[table]
  const repo = 'https://github.com/strawberrysusu/smart-planner/blob/main/src/main/java/com/planner/'
  return <>
    <div className="demo-toolbar">
      <h2 id="demo-table-title">{t.project} · {t[table]}<code>{name}</code></h2>
      <a className="demo-action" href={repo + entity} target="_blank" rel="noopener noreferrer">
        {entity.split('/')[1]}<Icon name="open_in_new" />
      </a>
    </div>
    <p>{t.columnsNote}</p>
    <Columns table={table} t={t} />
    <p className="demo-key-note">{t.keyNote}</p>
    <details key={table} className="demo-comparison">
      <summary>{t.demoColumns} · <code>{tables[table].name}</code></summary>
      <p>{table === 'schedules' ? t.scheduleNote : t.sampleNote}</p>
      <Columns table={table} t={t} demo />
    </details>
  </>
}

function Diagram({ t }: { t: DemoText }) {
  const entity = (table: Table) => <a href={viewLink(table, 'data')}>
    <strong>
      {t[table]}
      <span className={table === 'schedules' ? 'demo-tag demo-stored' : 'demo-tag'}>
        {table === 'schedules' ? t.demoDb : t.sample}
      </span>
      <code>{tables[table].name}</code>
    </strong>
    {tables[table].columns.map(([key]) => <code key={key}>{key}</code>)}
  </a>
  return <figure className="demo-card demo-erd">
    <figcaption>{t.erdNote}</figcaption>
    <div className="demo-relations">
      {entity('teams')}<span>1 ─ N</span>
      {entity('teamMembers')}<span>0..1 ─ 1</span>
      {entity('users')}<span>1 ─ N</span>
      {entity('schedules')}
    </div>
    <p>{t.erdCaption}</p>
  </figure>
}

export default function DemoPage() {
  const t = demoText[currentLanguage()]
  const { data, pending, error, notice, highlight, load } = useDemo(t)
  const busy = pending !== null
  const [{ table, section }, setView] = useState(() => readView(window.location.hash))
  const schedules = table === 'schedules'
  useEffect(() => {
    document.title = 'pentask — ' + t.title
    // 주소의 # 뒤에는 표 이름과 보기 방식만 남겨요. 서버에 보내거나 세션 값을 담지 않아요.
    const sync = () => setView(readView(window.location.hash))
    window.addEventListener('hashchange', sync)
    return () => window.removeEventListener('hashchange', sync)
  }, [t])

  function reset() {
    if (window.confirm(t.resetPrompt)) void load('DELETE')
  }
  const message = pending === 'GET' ? t.loading : pending === 'POST' ? t.saving : pending === 'DELETE' ? t.resetting : notice

  return <div className="demo-page">
    <header>
      <div className="demo-wrap">
        <a className="demo-brand" href="/calendar" aria-label={'pentask · ' + t.calendar}>
          <span><PentaskLogo className="size-5" /></span>pentask
        </a>
        <a className="demo-action" href="/calendar"><Icon name="calendar_month" />{t.calendar}</a>
        <a className="demo-action" href="https://github.com/strawberrysusu/smart-planner" target="_blank" rel="noopener noreferrer">
          {t.code}<Icon name="open_in_new" />
        </a>
      </div>
    </header>
    <main className="demo-wrap">
      <h1>{t.title}</h1>
      <p>{t.intro}</p>
      <nav className="demo-views" aria-label={t.views}>
        {(['data', 'columns', 'erd'] as const).map((key, index) =>
          <a key={key} href={viewLink(table, key)} aria-current={section === key ? 'page' : undefined}>
            <Icon name={['table_rows', 'view_column', 'account_tree'][index]} />{t[key]}
          </a>)}
      </nav>
      {section === 'erd' ? <Diagram t={t} /> :
        <div className="demo-grid">
          <nav className="demo-tables" aria-label={t.tables}>
            {tableNames.map(key => <a key={key} href={viewLink(key, section)}
              aria-current={table === key ? 'page' : undefined}>
              <Icon name={tables[key].icon} />{t[key]}
              {section === 'data' && data && <span className="demo-count">{data[key].length}</span>}
            </a>)}
          </nav>
          <section className="demo-card" aria-labelledby="demo-table-title">
            {section === 'columns' ? <Schema table={table} t={t} /> : <>
              <div className="demo-toolbar">
                <h2 id="demo-table-title">{t[table]}<code>{tables[table].name}</code></h2>
                <button className="demo-action" disabled={busy} onClick={() => void load('GET')}>
                  <Icon name="refresh" />{t.reload}
                </button>
                {schedules && <button className="demo-action" onClick={reset}
                  disabled={busy || !data || data.schedules.length <= SAMPLE_COUNT}>
                  <Icon name="restart_alt" />{t.reset}
                </button>}
              </div>
              <p>{schedules ? t.scheduleNote : t.sampleNote}</p>
              {schedules && data && <ScheduleForm t={t} data={data} busy={busy} save={input => void load('POST', input)} />}
              <p className="demo-status" role="status">{message}</p>
              {error && <p role="alert">{error}</p>}
              {data && <div className="demo-scroll" tabIndex={0} role="region" aria-label={t.data}>
                <Rows table={table} t={t} data={data} highlight={highlight} />
              </div>}
            </>}
          </section>
        </div>}
      <footer><Icon name="lock" /><span>{t.privacy} {t.session}</span></footer>
    </main>
  </div>
}
