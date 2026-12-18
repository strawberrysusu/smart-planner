import { useRef, useState } from 'react'
import { zoneFor, catalog, groups, recordFor, trackedDays, stage, type Garden, type Item } from './garden'
import { Meadow } from './Meadow'
import { Moss } from './Moss'
import { BalanceMeter } from './BalanceMeter'

import type { Command } from './useGardenAccount'
type Props = {
  iconOnly?: boolean
  garden: Garden
  update: (command: Command) => void
  today: string
  date: string
  load: number
  limit: number
  changeLimit: (limit: number) => void
  language: 'ko' | 'en' | 'ja'
  error: string
  ready: boolean
  retry?: () => void
}

function Drop() {
  return (
    <svg width="16" height="18" viewBox="0 0 12 14" shapeRendering="crispEdges" aria-hidden="true">
      <path d="M5 0h2v2h1v2h2v2h1v5h-1v2H8v1H4v-1H2v-2H1V6h1V4h2V2h1Z" fill="#232147" />
      <path d="M5 2h2v2h1v2h2v5H8v2H4v-2H2V6h2V4h1Z" fill="#5fcbff" />
      <path d="M4 6h2v2H5v2H3V8h1Z" fill="white" />
      <path d="M6 10h4v1H8v1H6Z" fill="#566cff" />
    </svg>
  )
}

export function GardenDock(props: Props) {
  const { garden: g, update, today, date, changeLimit, language, error, ready, retry } = props
  const dialog = useRef<HTMLDialogElement>(null)
  const [page, setPage] = useState(0)
  const [group, setGroup] = useState('')
  const [preview, setPreview] = useState<Item>()
  const [open, setOpen] = useState(false)
  const index = { ko: 0, en: 1, ja: 2 }[language]
  const t = (ko: string, en: string, ja: string) => [ko, en, ja][index]
  const pages = [t('이끼풀', 'Kokedama', '苔玉'), t('상점', 'Shop', 'お店'), t('진열장', 'Showcase', '飾り棚')]
  const stages = [t('아이', 'Kid', '子ども'), t('학생', 'Teen', '学生'), t('어른', 'Adult', '大人')]
  const dew = t('이슬', 'Dewdrops', 'しずく')
  const ideal = t('적정 범위', 'Ideal range', '理想の範囲')
  const day = recordFor(g, date)
  const bounds = day ?? g
  const { load, limit } = day ?? props
  const energy = t('하루 에너지', 'Daily energy', '1日のエネルギー')
  const range = bounds.low + '–' + bounds.high
  const hit = zoneFor(bounds, load) === 'ideal'
  const status = hit
    ? t('균형 잡힌 날', 'Balanced', 'ちょうどいい')
    : load < bounds.low
      ? t('여유 있어요', 'Below range', '余裕あり')
      : t('쉬어 가요', 'Above range', 'ひと休み')
  const { current } = g
  const level = stage(current)
  const locked = !!error || today !== g.next || !ready
  const name = (item: Item) => String(item[3 + index])
  const stats = (m: Garden['current']) => (
    <div className="kg-stats">
      <b>{stages[stage(m)]}</b>
      <span>
        {t('균형 일수', 'Balanced days', 'バランス達成日')} {m.balanced} / {trackedDays(m)}{' '}
        {trackedDays(m) > 0 && ' · ' + Math.round((m.balanced / trackedDays(m)) * 100) + '%'}
      </span>
      {!m.legacyDays && (
        <span>
          {t('미달', 'Under', '未満')} {trackedDays(m) - m.balanced - m.over} · {t('초과', 'Over', '超過')}{' '}
          {m.over}
        </span>
      )}
      <span>
        +{m.earned} {dew}
      </span>
    </div>
  )
  const items = catalog.filter(([id, slot]) => (!group || slot === group) && (page === 1 || g.owned.includes(id)))
  const go = (n: number) => {
    setPreview(undefined)
    setGroup('')
    setPage(n)
    dialog.current?.scrollTo(0, 0)
  }
  return (
    <>
      <button
        className={props.iconOnly ? 'kg-icon' : 'kg-launch'}
        type="button"
        aria-haspopup="dialog"
        aria-label={
          props.iconOnly ? pages[0] : [pages[0], energy, load + '/' + limit, dew, ideal, range, status].join(' ')
        }
        title={pages[0] + ' · ' + ideal + ' ' + range + ' · ' + status}
        onClick={() => {
          go(0)
          setOpen(true)
          dialog.current?.showModal()
        }}
      >
        <Moss look={current.look} level={level} />
        {!props.iconOnly && (
          <>
            <span>
              <b>{energy}</b> {load} / {limit}
              <BalanceMeter range={bounds} limit={limit} load={load} />
            </span>
            <span className="hidden lg:inline">
              {pages[0]} · {ideal} {range}
            </span>
          </>
        )}
      </button>
      <dialog
        ref={dialog}
        className="kg-dialog"
        aria-label={pages[page]}
        onClose={() => setOpen(false)}
        onKeyDown={(e) => e.stopPropagation()}
      >
        {open && (
          <div className="kg-shell" data-page={page}>
            <header>
              <button onClick={() => dialog.current?.close()}>← {t('달력', 'Calendar', 'カレンダー')}</button>
              <nav>
                {pages.map((label, n) => (
                  <button key={n} aria-current={page === n ? 'page' : undefined} onClick={() => go(n)}>
                    <svg
                      viewBox="0 0 24 24"
                      aria-hidden="true"
                      width="19"
                      height="19"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="1.8"
                      strokeLinejoin="round"
                      strokeLinecap="round"
                    >
                      <path
                        d={
                          [
                            'M12 12C6 12 3 9 3 4Q12 4 12 12V16M12 12Q12 3 21 3Q21 12 12 12M4 21Q5 15 12 15T20 21Z',
                            'M4 10V21H20V10M2 9L5 3H19L22 9Q20 15 15 10Q12 15 9 10Q4 15 2 9M9 21V15H15V21',
                            'M3 3H21V21H3ZM3 12H21M8 8V12M15 7V12M10 16V21M16 17V21',
                          ][n]
                        }
                      />
                    </svg>
                    {label}
                  </button>
                ))}
              </nav>
              <strong>
                {t('지갑', 'Wallet', '財布')} <Drop />
                {g.dew} {dew}
              </strong>
            </header>
            {locked && (
              <p role="status">
                {error || t('기록을 확인 중이에요.', 'Waiting for calendar and tasks.', '記録を確認中です。')}
                {retry && <button onClick={retry}>{t('다시 시도', 'Retry', '再試行')}</button>}
              </p>
            )}
            <div className="kg-title">
              <h1>
                <small aria-hidden="true">0{page + 1}</small>
                {pages[page]}
              </h1>
              <span>
                {page === 2
                  ? t('매달 마지막 모습이 남아요.', 'Each month keeps its final look.', '月末の姿を残します。')
                  : current.month.replace('-', ' · ')}
              </span>
            </div>
            {page === 2 ? (
              <section className="kg-shelf">
                {!g.shelf.length && (
                  <div className="kg-empty">
                    <Meadow>
                      <Moss look={current.look} level={level} />
                    </Meadow>
                    {t(
                      '이번 달이 끝나면 첫 이끼풀이 여기 놓여요.',
                      'Your first Kokedama arrives at the end of this month.',
                      '月末に最初の苔玉がここに並びます。',
                    )}
                  </div>
                )}
                {g.shelf.map((m) => (
                  <article key={m.month} data-stage={stage(m)}>
                    <Meadow>
                      <Moss look={m.look} level={stage(m)} />
                    </Meadow>
                    <h2>
                      {m.month}
                      <small>LV. 0{stage(m) + 1}</small>
                    </h2>
                    {stats(m)}
                    {m.days.length > 0 && (
                      <div className="kg-history" aria-label={m.month}>
                        {Array.from(
                          { length: new Date(Number(m.month.slice(0, 4)), Number(m.month.slice(5)), 0).getDate() },
                          (_, i) => {
                            const date = m.month + '-' + String(i + 1).padStart(2, '0')
                            const entry = m.days.find((day) => day.date === date)
                            return (
                              <span
                                key={date}
                                data-zone={entry?.zone}
                                style={
                                  i === 0
                                    ? { gridColumnStart: new Date(date + 'T00:00:00Z').getUTCDay() + 1 }
                                    : undefined
                                }
                                title={
                                  entry
                                    ? date +
                                      ' · ' +
                                      entry.load +
                                      '/' +
                                      entry.limit +
                                      ' · +' +
                                      entry.reward +
                                      ' ' +
                                      dew
                                    : date
                                }
                              >
                                {i + 1}
                              </span>
                            )
                          },
                        )}
                      </div>
                    )}
                  </article>
                ))}
              </section>
            ) : (
              <div className="kg-layout">
                <aside>
                  <div className="kg-portrait">
                    <div className="kg-lcd">
                      <span>
                        <i /> {current.month.replace('-', ' / ')}
                      </span>
                      <b>
                        LV. 0{level + 1} · {stages[level]}
                      </b>
                    </div>
                    <Meadow>
                      <Moss
                        look={preview ? { ...current.look, [preview[1]]: preview[0] } : current.look}
                        level={level}
                      />
                    </Meadow>
                    <div className="kg-caption">
                      <h2>
                        {preview ? name(preview) : t('이달의 이끼풀', 'This month’s Kokedama', '今月の苔玉')}
                      </h2>
                      {page === 0 ? (
                        <>
                          {stats(current)}
                          <div className="kg-growth">
                            <progress
                              max={current.milestones[2]}
                              value={current.balanced}
                              aria-label={t('성장', 'Growth', '成長')}
                            />
                            {stages.map((s, i) => (
                              <span key={s} data-grown={level >= i}>
                                <Moss look={current.look} level={i} />
                                <b>{s}</b> {current.milestones[i]}
                              </span>
                            ))}
                          </div>
                          <p>
                            {t(
                              '평일 수로 성장 목표를 정해요. 주말에도 자라요.',
                              'Goals are based on weekdays. Weekends count too.',
                              '平日数で目標が決まり、週末も成長します。',
                            )}
                          </p>
                        </>
                      ) : preview ? (
                        <button
                          className="kg-primary"
                          disabled={
                            locked ||
                            (!g.owned.includes(preview[0]) && g.dew < preview[2]) ||
                            current.look[preview[1]] === preview[0]
                          }
                          onClick={() => {
                            if (g.owned.includes(preview[0])) {
                              update({ kind: 'wear', item: preview[0] })
                              go(0)
                            } else update({ kind: 'buy', item: preview[0] })
                          }}
                        >
                          {g.owned.includes(preview[0])
                            ? current.look[preview[1]] === preview[0]
                              ? t('사용 중', 'Equipped', '使用中')
                              : t('착용하기', 'Equip now', '装着する')
                            : g.dew < preview[2]
                              ? t('부족한 이슬', 'Dewdrops needed', '不足分') + ' ' + (preview[2] - g.dew)
                              : t('구매하기', 'Buy', '購入') + ' · ' + preview[2] + ' ' + dew}
                        </button>
                      ) : (
                        <p>
                          {t(
                            '상품을 골라 미리 입혀 보세요.',
                            'Choose an item to try it on.',
                            '商品を選んで試着できます。',
                          )}
                        </p>
                      )}
                    </div>
                  </div>
                </aside>
                {page === 0 && (
                  <section className="kg-balance">
                    <h2>
                      {energy} · {status}
                    </h2>
                    <p>
                      {date} {day && ' · +' + day.reward + ' ' + dew}
                    </p>
                    <BalanceMeter range={bounds} limit={limit} load={load} />
                    <div className="kg-row">
                      <b>
                        {load} / {limit} {dew}
                      </b>
                      <span>
                        {ideal} {range}
                      </span>
                    </div>
                    <p>
                      {t(
                        '개인 일정과 미완료 할 일의 소모에서 회복을 빼요. 자정 이후 적정 범위면 이슬 10개와 성장 1일, 초과하면 이슬 5개만 받아요.',
                        'Personal events and open tasks count, minus recovery. After midnight, earn 10 Dewdrops and one growth day in range, or 5 without growth above it.',
                        '個人の予定と未完了タスクの消費から回復を引きます。日付が変わると範囲内でしずく10個と成長1日、超過は5個のみ。',
                      )}
                    </p>
                    <details>
                      <summary>{t('오늘부터 균형 설정', 'Set range from today', '今日からの設定')}</summary>
                      <fieldset disabled={locked}>
                        {[
                          t('하루 한도', 'Daily limit', '上限'),
                          t('최소', 'Min', '最小'),
                          t('최대', 'Max', '最大'),
                        ].map((label, i) => (
                          <label key={label}>
                            {label}
                            <select
                              value={[props.limit, g.low, g.high][i]}
                              onChange={(e) => {
                                const v = Number(e.target.value)
                                if (!i) return changeLimit(v)
                                update({
                                  kind: 'settings',
                                  limit: props.limit,
                                  low: i === 1 ? v : g.low,
                                  high: i === 2 ? v : g.high,
                                })
                              }}
                            >
                              {Array.from({ length: i === 0 ? 17 : props.limit + 1 }, (_, v) => v)
                                .filter((v) => (i === 0 ? v >= 6 : i === 1 ? v >= 1 && v < g.high : v > g.low))
                                .map((v) => (
                                  <option key={v}>{v}</option>
                                ))}
                            </select>
                          </label>
                        ))}
                      </fieldset>
                    </details>
                  </section>
                )}
                <section className="kg-inventory">
                  <h2>
                    {page === 1 ? t('상품 목록', 'Catalogue', '商品一覧') : t('꾸미기', 'Decorate', '着せ替え')}
                    <small>{items.length}</small>
                  </h2>
                  <div className="kg-tabs">
                    <button aria-pressed={!group} onClick={() => setGroup('')}>
                      {t('전체', 'All', 'すべて')}
                    </button>
                    {Object.entries(groups).map(([key, labels]) => (
                      <button key={key} aria-pressed={key === group} onClick={() => setGroup(key)}>
                        {labels[index]}
                      </button>
                    ))}
                  </div>
                  <div className={page === 1 ? 'kg-book' : 'kg-grid'}>
                    {items.map((item) => {
                      const [id, slot, cost] = item
                      const active = page === 1 ? preview?.[0] === id : current.look[slot] === id
                      return (
                        <button
                          key={id}
                          aria-pressed={active}
                          disabled={locked && page === 0}
                          onClick={() => (page === 1 ? setPreview(item) : update({ kind: 'wear', item: id }))}
                        >
                          <span className="kg-sample" data-slot={slot}>
                            <Moss look={{ [slot]: id }} level={0} thumbnail={slot} />
                          </span>
                          <b>{name(item)}</b>
                          {page === 1 ? (
                            g.owned.includes(id) ? (
                              t('보유 중', 'Owned', '購入済み')
                            ) : (
                              <span>
                                <Drop />
                                {cost}
                              </span>
                            )
                          ) : active ? (
                            '✓ ' + t('사용 중', 'Equipped', '使用中')
                          ) : (
                            t('착용', 'Equip', '装着')
                          )}
                        </button>
                      )
                    })}
                    {!items.length && (
                      <button
                        onClick={() => {
                          setPage(1)
                          setPreview(undefined)
                        }}
                      >
                        {t('상점 보기', 'Visit shop', 'お店へ')} →
                      </button>
                    )}
                  </div>
                </section>
              </div>
            )}
            <footer>
              {t(
                '같은 계정으로 로그인한 기기에서 동기화돼요.',
                'Synced across devices on this account.',
                '同じアカウントの端末間で同期します。',
              )}
            </footer>
          </div>
        )}
      </dialog>
    </>
  )
}
