// 이번 달 코케다마를 보고 돌보는 화면이에요. 상점에서 산 물을 주고, 영양제로 색을 바꾸고, 액세서리를 달아요.
// 이끼풀은 창가에 놓여 있고, 색과 액세서리는 책갈피로 나눠서 목록이 길어지지 않아요.
// 성장 단계와 남은 물건은 서버가 정해서 알려 줘요. 무엇을 하든 서버가 돌려준 모습으로 화면을 바꿔요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import HelpTip from './HelpTip'
import Kokedama, { AccessoryPicture, RestingKokedama } from './Kokedama'
import { ACCESSORY_NAMES, BODY, COLOR_NAMES, DECOR, GLASSES, MOSS, POTS, STAGE_NAMES, STANDS, describe, FLOWER_NAMES } from './kokedamaNames'
import MossScene from './MossScene'
import { CalendarPicture, ShelfPicture, StorePicture, TAB_ICONS } from './shopPictures'
import BackLink from './ui/components/BackLink'
import { PIC } from './ui/components/picturePalette'
import { tr } from './i18n'
import type { KokedamaColor, KokedamaStage, KokedamaView, ShelvedKokedama } from './types'
import './KokedamaPage.css'

// 오른쪽 책갈피. 색 말고는 그 자리의 액세서리 가운데 산 것만 보여요.
const KINDS = [
  { id: 'COLOR', name: '색', items: [] },
  { id: 'GLASSES', name: '안경', items: GLASSES },
  { id: 'DECOR', name: '장식', items: DECOR },
  { id: 'STAND', name: '받침', items: STANDS },
  { id: 'POT', name: '화분', items: POTS },
] as const
type Kind = (typeof KINDS)[number]['id']

// 색 책갈피의 아이콘: 세 가지 색 동그라미
const COLOR_ICON = (
  <svg viewBox="0 0 24 24" aria-hidden="true">
    <circle cx="8" cy="8" r="5.5" fill={PIC.green} />
    <circle cx="16.5" cy="10" r="5" fill={PIC.redLight} />
    <circle cx="11" cy="17" r="5" fill={PIC.amberLight} />
  </svg>
)

const CHECK = (
  <svg className="kokedama-check" viewBox="0 0 24 24" aria-hidden="true">
    <circle cx="12" cy="12" r="12" fill={PIC.green} />
    <path d="M6.5 12.5l3.5 3.5 7.5-8" fill="none" stroke={PIC.paper} strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
)

type Props = {
  onBack: () => void
  onOpenShop: () => void
  onOpenCalendar?: () => void // 캘린더 아이콘. 상점처럼 이끼풀과 상점을 오간 뒤에도 바로 캘린더로 가요
}

// 다음 모습까지 몇 번 남았는지 알려 주는 글
function growthText({ stage, waterUsed }: KokedamaView) {
  if (waterUsed === 0) return tr('물을 주면 이끼풀이 깨어나요.')
  if (stage === 'EARLY') return tr('물을 {0}번 더 주면 새싹이 나요.', 3 - waterUsed)
  if (stage === 'MIDDLE') return tr('물을 {0}번 더 주면 꽃이 펴요.', 6 - waterUsed)
  return tr('다 자랐어요. 물을 더 줘도 모습은 그대로예요.')
}

// ? 버튼을 누르거나 마우스를 올리면 나오는 성장 단계 설명
// 첫 줄은 아직 물을 주지 않아 잠든 모습이에요.
const STAGE_HELP: [KokedamaStage, string, string, boolean][] = [
  ['EARLY', '잠자는 중', '물 0번. 아직 물을 주지 않아 잠들어 있어요. 물을 한 번 주면 깨어나요.', true],
  ['EARLY', '초기', '물 1~2번. 막 깨어난 작은 이끼풀이에요.', false],
  ['MIDDLE', '중기', '물 3~5번. 새싹이 자라고 몸이 커져요.', false],
  ['LATE', '후기', '물 6번부터. 꽃이 활짝 핀 다 자란 모습이에요.', false],
]

function StageHelp({ color }: { color: KokedamaColor }) {
  return (
    <HelpTip label={tr('자라는 단계 설명')}>
        {STAGE_HELP.map(([stage, name, text, sleeping]) => (
          <span key={name} className="kokedama-help-row">
            <Kokedama stage={stage} color={color} accessories={[]} label="" sleeping={sleeping} />
            <span><strong>{tr(name)}</strong>{tr(text)}</span>
          </span>
        ))}
        <span className="kokedama-help-foot">{tr('달이 바뀌면 지금 모습 그대로 선반에 놓이고, 새 이끼풀이 잠든 모습부터 다시 자라요.')}</span>
    </HelpTip>
  )
}

// 선반에 놓인 이끼풀이 어떤 모습인지 설명하는 글
const shelvedText = ({ stage, color, accessories, flower }: ShelvedKokedama) =>
  stage === 'RESTING' ? tr('아무것도 하지 않은 달의 잠든 이끼풀') : describe(stage, color, accessories, flower ?? undefined)

const shelvedMonth = ({ month }: ShelvedKokedama) => tr('{0}년 {1}월', month.slice(0, 4), Number(month.slice(5)))

const ShelvedPicture = ({ past }: { past: ShelvedKokedama }) => past.stage === 'RESTING'
  ? <RestingKokedama label={shelvedText(past)} />
  : <Kokedama stage={past.stage} color={past.color} accessories={past.accessories} flower={past.flower ?? undefined} label={shelvedText(past)} />

function KokedamaPage({ onBack, onOpenShop, onOpenCalendar }: Props) {
  const [view, setView] = useState<KokedamaView | null>(null)
  const [shelf, setShelf] = useState<ShelvedKokedama[] | null>(null)
  const [asking, setAsking] = useState<KokedamaColor | null>(null) // 영양제로 얻을지 묻고 있는 색
  const [kind, setKind] = useState<Kind>('COLOR')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 선반에서 고른 달. big 이면 크게 보는 중이고, 선반으로 돌아오면 보던 이끼풀에 초점을 돌려줘요.
  const [picked, setPicked] = useState<{ month: string; big: boolean } | null>(null)
  const shelfDialog = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    let cancelled = false
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setView(result.data)
      else setError(result.message)
    })
    // 선반을 못 읽어도 이번 달 코케다마는 돌볼 수 있게, 그때는 선반 아이콘만 숨겨요.
    void api<ShelvedKokedama[]>('GET', '/api/kokedama/shelf').then((result) => {
      if (!cancelled && result.ok) setShelf(result.data)
    })
    return () => { cancelled = true }
  }, [])

  async function change(method: 'POST' | 'PUT', path: string, body: unknown, done: (next: KokedamaView) => string) {
    if (busy) return
    setBusy(true)
    setAsking(null)
    setError('')
    setStatus('')
    const result = await api<KokedamaView>(method, `/api/kokedama/${path}`, body)
    setBusy(false)
    if (!result.ok || result.data === null) {
      setError(result.message)
      return
    }
    setView(result.data)
    setStatus(done(result.data))
  }

  function water(current: KokedamaView) {
    // 지금까지 준 횟수를 함께 보내요. 답을 못 받아 다시 눌러도 서버가 같은 요청인 것을 알아봐요.
    void change('POST', 'water', { waterUsed: current.waterUsed }, (next) =>
      next.stage !== current.stage ? tr('물을 줬어요. 이끼풀이 자랐어요!') : tr('물을 줬어요.'))
  }

  function changeFlower(current: KokedamaView) {
    // 물처럼 지금까지 쓴 꽃씨 수를 함께 보내요. 다시 눌러도 한 번만 써요.
    void change('POST', 'flower', { seedUsed: current.seedUsed ?? 0 }, (next) =>
      next.flower ? tr('꽃이 바뀌었어요: {0}', tr(FLOWER_NAMES[next.flower])) : '')
  }

  function pickColor(color: KokedamaColor) {
    void change('PUT', 'color', { color }, () => tr('{0} 색으로 바꿨어요.', tr(COLOR_NAMES[color])))
  }

  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const big = picked?.big ? shelf?.find((past) => past.month === picked.month) : undefined
  return (
    <div className="kokedama-page">
      <div className="page-head">
        <h1>{tr('이끼풀')}</h1>
        <div className="kokedama-links">
          <BackLink onClick={onBack} label={tr('돌아가기')} />
          {shelf !== null && (
            <button type="button" className="kokedama-icon-button" aria-haspopup="dialog" aria-label={tr('선반')} title={tr('선반')} onClick={() => shelfDialog.current?.showModal()}>
              <ShelfPicture />
            </button>
          )}
          <button type="button" className="kokedama-icon-button" aria-label={tr('상점')} title={tr('상점')} onClick={onOpenShop}>
            <StorePicture />
          </button>
          {onOpenCalendar && (
            <button type="button" className="kokedama-icon-button" aria-label={tr('캘린더')} title={tr('캘린더')} onClick={onOpenCalendar}>
              <CalendarPicture />
            </button>
          )}
        </div>
      </div>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {view === null && error === '' && <p className="sub">{tr('불러오는 중...')}</p>}

      {view !== null && (
        <div className="kokedama-layout">
          <section className="panel kokedama-home" aria-labelledby="kokedama-title">
            <figure className="kokedama-stage">
              <MossScene>
                <Kokedama
                  stage={view.stage}
                  color={view.color}
                  accessories={attached}
                  flower={view.flower ?? undefined}
                  label={view.waterUsed === 0 ? tr('아직 물을 주지 않아 잠든 이끼풀') : describe(view.stage, view.color, attached, view.flower ?? undefined)}
                  fit="xMidYMax meet"
                  sleeping={view.waterUsed === 0}
                />
              </MossScene>
              <figcaption>
                <h2 id="kokedama-title">{tr('{0}월의 이끼풀', Number(view.month.slice(5)))}</h2> · {view.waterUsed === 0 ? tr('잠자는 중') : tr(STAGE_NAMES[view.stage])}
              </figcaption>
            </figure>
            <div className="kokedama-water">
              <p>
                <strong>{growthText(view)}</strong>
                <span>{tr('물 {0}번', view.waterUsed)}<StageHelp color={view.color} /></span>
              </p>
              {/* 꽃이 피는 여섯 번까지 준 물을 칸으로 보여 줘요 */}
              <ol className="kokedama-drops" aria-hidden="true">
                {Array.from({ length: 6 }, (_, i) => <li key={i} data-full={i < view.waterUsed ? '' : undefined}>{TAB_ICONS.CARE}</li>)}
              </ol>
              <button type="button" className="btn-primary" disabled={busy || view.waterLeft === 0} onClick={() => water(view)}>
                {tr('물 주기 ({0}개 남음)', view.waterLeft)}
              </button>
              {view.waterLeft === 0 && <p className="sub small">{tr('물은 상점에서 살 수 있어요.')}</p>}
              {(view.seedLeft ?? 0) > 0 && (
                <button type="button" className="btn-secondary kokedama-seed" disabled={busy} onClick={() => changeFlower(view)}>
                  {tr('랜덤 꽃 바꾸기 ({0}개 남음)', view.seedLeft ?? 0)}
                </button>
              )}
            </div>
            <p className="status" role="status">
              {status}
            </p>
          </section>

          <section className="panel kokedama-side" aria-label={tr('이끼풀 꾸미기')}>
            <div className="kokedama-tabs" role="group" aria-label={tr('물건 종류')}>
              {KINDS.map(({ id, name }) => (
                <button key={id} type="button" aria-pressed={id === kind} onClick={() => { setKind(id); setAsking(null) }}>
                  {id === 'COLOR' ? COLOR_ICON : TAB_ICONS[id]}
                  {tr(name)}
                </button>
              ))}
            </div>
            {kind === 'COLOR' ? (
              <>
                <p className="sub small">
                  {tr('새 색은 영양제 1개로 얻어요. 얻은 색은 이번 달 동안 자유롭게 바꿀 수 있어요. 영양제 {0}개 남음', view.nutrientLeft)}
                </p>
                <div className="kokedama-choices">
                  {(Object.keys(COLOR_NAMES) as KokedamaColor[]).map((color) => {
                    const owned = view.ownedColors.includes(color)
                    return (
                      <button
                        key={color}
                        type="button"
                        aria-pressed={view.color === color}
                        aria-label={owned ? tr(COLOR_NAMES[color]) : tr('{0}, 영양제 필요', tr(COLOR_NAMES[color]))}
                        disabled={busy || view.color === color || (!owned && view.nutrientLeft === 0)}
                        // 새 색은 영양제를 하나 쓰고 되돌릴 수 없으니 물어봐요. 이미 얻은 색은 바로 바꿔요.
                        onClick={() => owned ? pickColor(color) : setAsking(color)}
                      >
                        <span className="kokedama-swatch" style={{ backgroundColor: MOSS[color] }} aria-hidden="true" />
                        {tr(COLOR_NAMES[color])}
                        <span className="sub small">{view.color === color ? tr('사용 중') : owned ? tr('얻음') : tr('영양제 1개')}</span>
                      </button>
                    )
                  })}
                </div>
                {asking !== null && (
                  <div className="ask" role="group" aria-label={tr('새 색 얻기')}>
                    <span>{tr('영양제 1개를 써서 {0} 색을 얻을까요?', tr(COLOR_NAMES[asking]))}</span>
                    <button key={asking} type="button" className="btn-primary" autoFocus disabled={busy} onClick={() => pickColor(asking)}>{tr('얻기')}</button>
                    <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>{tr('취소')}</button>
                  </div>
                )}
              </>
            ) : (
              <>
                <p className="kokedama-rule">
                  {kind === 'DECOR' && <strong>{tr('옆에 놓는 장식 {0} / 2', attached.filter((item) => DECOR.includes(item) && !BODY.includes(item)).length)}</strong>}
                  <span className="sub small">{tr('누르면 달고, 다시 누르면 떼요.')}</span>
                </p>
                <div className="kokedama-choices">
                  {view.accessories.filter(({ item }) => (KINDS.find((each) => each.id === kind)!.items as readonly string[]).includes(item)).map(({ item, attached: on }) => (
                    <button
                      key={item}
                      type="button"
                      aria-pressed={on}
                      disabled={busy}
                      onClick={() => void change('PUT', 'accessory', { item, attached: !on }, () =>
                        on ? tr('{0}: 떼어서 보관함에 넣었어요.', tr(ACCESSORY_NAMES[item])) : tr('{0}: 달았어요.', tr(ACCESSORY_NAMES[item])))}
                    >
                      {on && CHECK}
                      <AccessoryPicture item={item} />
                      {tr(ACCESSORY_NAMES[item])}
                    </button>
                  ))}
                  <button type="button" className="kokedama-more" onClick={onOpenShop}>
                    <StorePicture />
                    {tr('상점에서 더 보기')}
                  </button>
                </div>
              </>
            )}
          </section>
        </div>
      )}

      {shelf !== null && (
        // 바깥을 누르면 닫혀요. 안쪽은 모두 .kokedama-shelf-body 라서 dialog 자신이 눌리는 곳은 바깥뿐이에요.
        <dialog ref={shelfDialog} className="kokedama-shelf-dialog" aria-labelledby="kokedama-shelf-title" onClose={() => setPicked(null)} onClick={(e) => { if (e.target === e.currentTarget) e.currentTarget.close() }}>
          <div className="kokedama-shelf-body">
            <div className="kokedama-shelf-head">
              {big && (
                <button type="button" className="btn-secondary" autoFocus onClick={() => setPicked({ month: big.month, big: false })}>
                  {tr('선반')}
                </button>
              )}
              <h2 id="kokedama-shelf-title" className={big && 'kokedama-shelf-month'}>{big ? shelvedMonth(big) : tr('선반')}</h2>
              <button type="button" className="btn-secondary" onClick={() => shelfDialog.current?.close()}>{tr('닫기')}</button>
            </div>
            {big ? (
              <div className="kokedama-shelf-big">
                <ShelvedPicture past={big} />
                <p>{shelvedText(big)}</p>
              </div>
            ) : (
              <p className="sub small">
                {shelf.length === 0
                  ? tr('이번 달이 끝나면 지금 모습 그대로 여기에 놓이고, 새 이끼풀을 키우기 시작해요.')
                  : tr('지난달까지 키운 이끼풀이에요. 누르면 크게 볼 수 있어요.')}
              </p>
            )}
            {!big && shelf.length > 0 && (
              <ul className="kokedama-shelf">
                {shelf.map((past) => (
                  <li key={past.month}>
                    <button
                      type="button"
                      aria-label={tr('{0} 크게 보기', `${shelvedMonth(past)}, ${shelvedText(past)}`)}
                      autoFocus={past.month === picked?.month}
                      onClick={() => setPicked({ month: past.month, big: true })}
                    >
                      <ShelvedPicture past={past} />
                      <span>{shelvedMonth(past)}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </dialog>
      )}
    </div>
  )
}

export function ShowcasePage({ onBack }: Pick<Props, 'onBack'>) {
  const [shelf, setShelf] = useState<ShelvedKokedama[] | null>(null)
  const [error, setError] = useState('')
  const [picked, setPicked] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    void api<ShelvedKokedama[]>('GET', '/api/kokedama/shelf').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setShelf(result.data)
      else setError(result.message)
    })
    return () => { cancelled = true }
  }, [])

  const big = picked ? shelf?.find((past) => past.month === picked) : undefined
  return (
    <div className="kokedama-page">
      <div className="page-head">
        <h1>{tr('진열장')}</h1>
        <div className="kokedama-links">
          <BackLink onClick={onBack} label={tr('돌아가기')} />
        </div>
      </div>
      {error !== '' && <p className="error" role="alert">{error}</p>}
      {shelf === null && error === '' && <p className="sub">{tr('불러오는 중...')}</p>}
      {shelf !== null && (
        <section className="panel kokedama-showcase" aria-label={tr('진열장')}>
          {big ? (
            <>
              <div className="kokedama-shelf-head">
                <button type="button" className="btn-secondary" onClick={() => setPicked(null)}>{tr('진열장')}</button>
                <h2 className="kokedama-shelf-month">{shelvedMonth(big)}</h2>
              </div>
              <div className="kokedama-shelf-big">
                <ShelvedPicture past={big} />
                <p>{shelvedText(big)}</p>
              </div>
            </>
          ) : (
            <>
              <p className="sub small">
                {shelf.length === 0
                  ? tr('이번 달이 끝나면 지금 모습 그대로 여기에 놓이고, 새 이끼풀을 키우기 시작해요.')
                  : tr('지난달까지 키운 이끼풀이에요. 누르면 크게 볼 수 있어요.')}
              </p>
              {shelf.length > 0 && (
                <ul className="kokedama-shelf">
                  {shelf.map((past) => (
                    <li key={past.month}>
                      <button
                        type="button"
                        aria-label={tr('{0} 크게 보기', `${shelvedMonth(past)}, ${shelvedText(past)}`)}
                        onClick={() => setPicked(past.month)}
                      >
                        <ShelvedPicture past={past} />
                        <span>{shelvedMonth(past)}</span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </>
          )}
        </section>
      )}
    </div>
  )
}

export default KokedamaPage
