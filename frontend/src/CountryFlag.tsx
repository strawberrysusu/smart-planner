import type { FlagCountry } from './settingsI18n'

function CountryFlag({ country, languageOnly = false }: { country: FlagCountry; languageOnly?: boolean }) {
  const className = languageOnly ? 'flag' : 'settings-flag'
  const dataCountry = languageOnly ? undefined : country
  if (country === 'KR') {
    return (
      <svg className={className} data-country={dataCountry} viewBox="-72 -48 144 96" aria-hidden="true">
        <path fill="#fff" d="M-72-48H72v96H-72z" />
        <g stroke="#000" strokeWidth="4">
          <path
            transform="rotate(33.69)"
            d="M-50-12v24m6 0v-24m6 0v24m76 0V1m0-2v-11m6 0v11m0 2v11m6 0V1m0-2v-11"
          />
          <path
            transform="rotate(-33.69)"
            d="M-50-12v24m6 0V1m0-2v-11m6 0v24m76 0V1m0-2v-11m6 0v24m6 0V1m0-2v-11"
          />
        </g>
        <g transform="rotate(33.69)">
          <circle r="24" fill="#cd2e3a" />
          <path fill="#0047a0" d="M-24 0a12 12 0 0 0 24 0a12 12 0 0 1 24 0a24 24 0 0 1-48 0z" />
        </g>
      </svg>
    )
  }
  if (country === 'JP') {
    return (
      <svg className={className} data-country={dataCountry} viewBox="0 0 30 20" aria-hidden="true">
        <path fill="#fff" d="M0 0h30v20H0z" />
        <circle cx="15" cy="10" r="6" fill="#bc002d" />
      </svg>
    )
  }
  return (
    <svg className={className} data-country={dataCountry} viewBox="0 0 39 26" aria-hidden="true">
      <path fill="#fff" d="M0 0h39v26H0z" />
      <path stroke="#b31942" strokeWidth="2" d="M0 1h39M0 5h39M0 9h39M0 13h39M0 17h39M0 21h39M0 25h39" />
      <path fill="#0a3161" d="M0 0h15.6v14H0z" />
      <path
        stroke="#fff"
        strokeWidth=".9"
        strokeLinecap="round"
        strokeDasharray="0 2.6"
        d="M1.3 1.4h13.1M1.3 4.2h13.1M1.3 7h13.1M1.3 9.8h13.1M1.3 12.6h13.1M2.6 2.8h10.5M2.6 5.6h10.5M2.6 8.4h10.5M2.6 11.2h10.5"
      />
    </svg>
  )
}

export default CountryFlag
