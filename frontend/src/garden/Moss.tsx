import type { Look } from './garden'

const colors = {
  fern: ['#d6fa80', '#90d459', '#47a36b', '#327260'],
  lime: ['#fff598', '#ccdc46', '#85b63b', '#598343'],
  sea: ['#b5ffe0', '#59dacc', '#2d9ca1', '#366184'],
  rose: ['#ffe1e3', '#ff96ad', '#e65d88', '#994374'],
  iris: ['#ead6ff', '#bc9af8', '#8865ca', '#604597'],
  sun: ['#fff8a1', '#ffd052', '#ef893b', '#bd594b'],
}
const paint: Record<string, string> = {
  x: '#302647',
  w: '#fff9dc',
  r: '#fd637b',
  p: '#ffacac',
  b: '#966044',
  o: '#f39849',
  y: '#ffda56',
  a: '#85def3',
  v: '#70699e',
  g: '#53b85e',
  d: '#328269',
}
const sprites = {
  sprout: [
    'xxxx......xxxx',
    'xgggxx..xxgggx',
    'xdggggxxggggdx',
    '.xddggxxggddx.',
    '..xxxxddxxxx..',
    '......xx......',
  ],
  bloom: ['..xxx..', '.xprpx.', 'xxrrrxx', 'xrryrrx', 'xxrrrxx', '.xprpx.', '..xxx..'],
  bow: ['xxx.....xxx', 'xprxx.xxprx', 'xrrrxxxrrrx', 'xprrryrrrpx', 'xxxxxrxxxxx', '...xr.rx...', '..xx...xx..'],
  bell: ['..xxx..', '.xyyyx.', 'xwyyyyx', 'xyyyyox', 'xxxxxxx', '..xox..', '..xxx..'],
  twine: ['.xxx...xxx.', 'xwwxx.xxwwx', 'xwwwwxwwwwx', '.xxxxwxxxx.', '....x.x....', '...x...x...'],
  round: ['..xxxx...xxxx..', '.x....x.x....x.', 'xx....xxx....xx', '.x....x.x....x.', '..xxxx...xxxx..'],
  shades: ['xxxxxxxxxxxxxxx', '.xxvxxxxxxvxxx.', '.xvxxxx.xxvxxx.', '..xxxx...xxxx..'],
  dish: [
    'xxxxxxxxxxxxxxxxxxxxxxxxxxxx',
    'xwwwwwwwwwwwwwwwwwwwwwwwwwwx',
    '.xaaaaaaaaaaaaaaaaaaaaaaaax.',
    '...xxvvvvvvvvvvvvvvvvvvxx...',
    '.....xxxxxxxxxxxxxxxxxx.....',
  ],
  wood: [
    '..xxxxxxxxxxxxxxxxxxxxxx..',
    '.xoooooooooooooooooooooox.',
    'xxbbbbbbbbbbbbbbbbbbbbbbxx',
    'xxxxxxxxxxxxxxxxxxxxxxxxxx',
    '..xx..................xx..',
  ],
  pot: [
    'xxxxxxxxxxxxxxxxxxxxxxxxxx',
    'xppoooooooooooooooooooooox',
    'xxbbbbbbbbbbbbbbbbbbbbbbxx',
    '.xoooooooooooooooooooooox.',
    '..xowwowwowwowwowwowwoox..',
    '..xoooooooooooooooooooox..',
    '...xbbbbbbbbbbbbbbbbbbx...',
    '....xxxxxxxxxxxxxxxxxx....',
  ],
  mushroom: [
    '...xxxx...',
    '..xrrrwx..',
    '.xwwrrrrx.',
    'xrwwrrwwrx',
    'xrrrrrwwrx',
    'xxxxxxxxxx',
    '...xwwx...',
    '..xwwwwx..',
    '..xxxxxx..',
  ],
  house: [
    '....xx....',
    '...xrrx...',
    '..xrrrrx..',
    '.xrrrorrx.',
    'xrrrrrrrrx',
    '.xwwwwwwx.',
    '.xwaawbbx.',
    '.xwaawbbx.',
    '.xwwwwbbx.',
    '.xxxxxxxx.',
  ],
  bee: [
    '...xx.xx...',
    '..xwwxwwx..',
    '..xaaxaax..',
    '..xxxxxxx..',
    '.xyyxxyyxx.',
    'xxxyxxyyxxx',
    '.xyyxxyyxx.',
    '..xxxxxxx..',
  ],
  cat: [
    'xx....xx..',
    'xpx..xpx..',
    'xoooooox..',
    'xoxwwxox..',
    'xwwppwwx.x',
    '.xowwox..x',
    '.xowwooxox',
    '.xxxxxxxx.',
  ],
}

// Group equal-colour pixels into one SVG path per ink.
function Sprite({ rows, x, y }: { rows: string[]; x: number; y: number }) {
  const paths: Record<string, string> = {}
  rows.forEach((row, j) =>
    [...row].forEach((ink, i) => {
      if (ink !== '.') paths[ink] = (paths[ink] ?? '') + 'M' + i + ' ' + j + 'h1v1h-1Z'
    }),
  )
  return (
    <g transform={`translate(${x} ${y})`}>
      {Object.entries(paths).map(([key, d]) => (
        <path key={key} d={d} fill={paint[key]} />
      ))}
    </g>
  )
}

export function Moss({ look, level, thumbnail }: { look: Look; level: number; thumbnail?: keyof Look }) {
  const [highlight, light, mid, shadow] = colors[look.color as keyof typeof colors] ?? colors.fern
  const item = thumbnail && look[thumbnail]
  const bounds = {
    base: '5 24 30 24',
    glasses: '11 14 18 18',
    knot: '12 21 16 16',
    decor: '-2 25 14 14',
    friend: item === 'bee' ? '27 1 17 17' : '27 24 16 16',
    color: '3 1 34 38',
  }
  const body = !thumbnail || thumbnail === 'color'
  const scale = thumbnail ? 1 : [0.76, 0.9, 1][level]
  const draw = (id: Look[keyof Look], x: number, y: number) =>
    id && id in sprites ? <Sprite rows={sprites[id as keyof typeof sprites]} x={x} y={y} /> : null
  return (
    <svg viewBox={thumbnail ? bounds[thumbnail] : '0 0 40 40'} aria-hidden="true" shapeRendering="crispEdges">
      {body && <path d="M4 35h32v2H4z" opacity=".24" fill={paint.x} />}
      {look.base !== 'pot' && draw(look.base, look.base === 'wood' ? 7 : 6, 33)}
      <g transform={`translate(20 34) scale(${scale}) translate(-20 -34)`}>
        {body && (
          <>
            <Sprite rows={sprites.sprout} x={13} y={6} />
            {level > 0 && <Sprite rows={sprites.bloom} x={17} y={1} />}
            {level === 2 && [10, 24].map((x) => <Sprite key={x} rows={sprites.bloom} x={x} y={4} />)}
            <path fill={paint.x} d="M15 11h10v1h4v2h2v3h2v3h1v9h-2v3h-3v2H11v-2H8v-3H6v-9h1v-3h2v-3h2v-2h4Z" />
            <path fill={shadow} d="M15 12h10v1h3v2h2v3h2v3h1v7h-2v3h-3v2H12v-2H9v-3H7v-7h1v-3h2v-3h2v-2h3Z" />
            <path fill={mid} d="M15 12h10v1h3v2h2v3h2v8h-2v2h-3v2H12v-1H9v-2H7v-6h1v-3h2v-3h2v-2h3Z" />
            <path fill={light} d="M15 12h10v1h2v2h2v3h1v5h-2v2h-3v2H12v-1H9v-2H8v-5h2v-4h2v-2h3Z" />
            <path
              fill={highlight}
              d="M13 15h3v-2h5v1h-4v2h-3v2h-3v-2h2ZM10 19h2v1h-2ZM22 15h2v1h-2ZM18 17h1v1h-1Z"
            />
            <path fill={shadow} d="M25 17h2v1h-2ZM9 22h1v1H9ZM29 19h1v2h-1ZM15 28h2v1h-2ZM26 27h2v1h-2Z" />
            <path fill={paint.x} d="M14 20h3v4h-3ZM23 20h3v4h-3ZM18 24h1v1h2v-1h1v2h-4Z" />
            <path fill="white" d="M14 20h1v1h-1ZM23 20h1v1h-1Z" />
            <path fill={paint.p} d="M11 24h4v2h-4ZM25 24h4v2h-4Z" />
          </>
        )}
        {draw(look.glasses, 13, 19)}
        {look.knot && body && (
          <path
            fill={look.knot === 'twine' ? paint.w : paint.r}
            d="M8 27h4v1h5v1h6v-1h5v-1h4v1h-4v1h-5v1h-6v-1h-5v-1H8Z"
          />
        )}
        {draw(look.knot, look.knot === 'bell' ? 17 : 15, 26)}
      </g>
      {look.base === 'pot' && draw(look.base, 7, 30)}
      {draw(look.decor, 1, 28)}
      {draw(look.friend, 29, look.friend === 'bee' ? 6 : 28)}
    </svg>
  )
}
