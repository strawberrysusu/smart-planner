// 이번 달 코케다마를 보고 돌보는 화면이에요. 상점에서 산 물을 주고, 영양제로 색을 바꾸고, 액세서리를 달아요.
// 성장 단계와 남은 물건은 서버가 정해서 알려 줘요. 무엇을 하든 서버가 돌려준 모습으로 화면을 바꿔요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import Kokedama, { AccessoryPicture, RestingKokedama } from './Kokedama'
import { ACCESSORY_NAMES, COLOR_NAMES, DECOR, FURNITURE, GLASSES, MOSS, STAGE_NAMES, describe } from './kokedamaNames'
import { ShelfPicture, StorePicture } from './shopPictures'
import BackLink from './ui/components/BackLink'
import { tr } from './i18n'
import type { KokedamaColor, KokedamaView, ShelvedKokedama } from './types'
import './KokedamaPage.css'

type Props = {
  onBack: () => void
  onOpenShop: () => void
}

// 다음 모습까지 몇 번 남았는지 알려 주는 글
function growthText({ stage, waterUsed }: KokedamaView) {
  if (stage === 'EARLY') return tr('물을 {0}번 더 주면 새싹이 나요.', 3 - waterUsed)
  if (stage === 'MIDDLE') return tr('물을 {0}번 더 주면 꽃이 펴요.', 6 - waterUsed)
  return tr('다 자랐어요. 물을 더 줘도 모습은 그대로예요.')
}

// 선반에 놓인 이끼풀이 어떤 모습인지 설명하는 글
const shelvedText = ({ stage, color, accessories, flower }: ShelvedKokedama) =>
  stage === 'RESTING' ? tr('아무것도 하지 않은 달의 잠든 이끼풀') : describe(stage, color, accessories, flower)

const shelvedMonth = ({ month }: ShelvedKokedama) => tr('{0}년 {1}월', month.slice(0, 4), Number(month.slice(5)))

const ShelvedPicture = ({ past }: { past: ShelvedKokedama }) => past.stage === 'RESTING'
  ? <RestingKokedama label={shelvedText(past)} />
  : <Kokedama stage={past.stage} color={past.color} accessories={past.accessories} flower={past.flower} label={shelvedText(past)} />

function KokedamaPage({ onBack, onOpenShop }: Props) {
  const [view, setView] = useState<KokedamaView | null>(null)
  const [shelf, setShelf] = useState<ShelvedKokedama[] | null>(null)
  const [asking, setAsking] = useState<KokedamaColor | null>(null) // 영양제로 얻을지 묻고 있는 색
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
          <section className="panel kokedama-view" aria-labelledby="kokedama-title">
            <h2 id="kokedama-title">{tr('{0}월의 이끼풀', Number(view.month.slice(5)))}</h2>
            <Kokedama
              stage={view.stage}
              color={view.color}
              accessories={attached}
              label={describe(view.stage, view.color, attached)}
            />
            <p>
              <strong>{tr(STAGE_NAMES[view.stage])}</strong> · {tr('물 {0}번', view.waterUsed)}
            </p>
            <p className="sub small">{growthText(view)}</p>
            <button type="button" className="btn-primary" disabled={busy || view.waterLeft === 0} onClick={() => water(view)}>
              {tr('물 주기 ({0}개 남음)', view.waterLeft)}
            </button>
            {view.waterLeft === 0 && <p className="sub small">{tr('물은 상점에서 살 수 있어요.')}</p>}
            <p className="status" role="status">
              {status}
            </p>
          </section>

          <div className="kokedama-side">
            <section className="panel" aria-labelledby="kokedama-color-title">
              <h2 id="kokedama-color-title">{tr('색')}</h2>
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
            </section>

            <section className="panel" aria-labelledby="kokedama-accessory-title">
              <h2 id="kokedama-accessory-title">{tr('액세서리')}</h2>
              {view.accessories.length === 0 ? (
                <p className="sub small">{tr('아직 산 액세서리가 없어요.')}</p>
              ) : (
                <>
                  <p className="sub small">{tr('누르면 달고, 다시 누르면 떼요. 안경은 하나, 받침과 화분도 하나, 옆에 놓는 장식은 두 개까지예요.')}</p>
                  {[{ name: '안경', items: GLASSES }, { name: '장식', items: DECOR }, { name: '가구', items: FURNITURE }].map(({ name, items }) => {
                    const mine = view.accessories.filter(({ item }) => items.includes(item))
                    return mine.length > 0 && (
                      <div key={name} role="group" aria-labelledby={`kokedama-${name}`}>
                        <h3 id={`kokedama-${name}`} className="kokedama-kind">{tr(name)}</h3>
                        <div className="kokedama-choices">
                          {mine.map(({ item, attached: on }) => (
                            <button
                              key={item}
                              type="button"
                              aria-pressed={on}
                              disabled={busy}
                              onClick={() => void change('PUT', 'accessory', { item, attached: !on }, () =>
                                on ? tr('{0}: 떼어서 보관함에 넣었어요.', tr(ACCESSORY_NAMES[item])) : tr('{0}: 달았어요.', tr(ACCESSORY_NAMES[item])))}
                            >
                              <AccessoryPicture item={item} />
                              {tr(ACCESSORY_NAMES[item])}
                              <span className="sub small">{on ? tr('달았음') : tr('보관 중')}</span>
                            </button>
                          ))}
                        </div>
                      </div>
                    )
                  })}
                </>
              )}
            </section>
          </div>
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

export default KokedamaPage
