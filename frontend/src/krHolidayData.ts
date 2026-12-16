// 전국 관공서 기준. 기념일·지방공휴일·사전투표일·개인 휴무는 포함하지 않는다.
// 2026-12-11 검토. 2024~2027년의 발표된 음력·대체·선거·임시공휴일을 번들한다.
// 운영 QA: 각 월력요항의 '관공서의 공휴일' 표와 대조하고, 발간 이후 지정·개정도 반영한다.
// 2024 과기정통부 https://www.kasi.re.kr/publication/post/newsMaterial/29633
// 2025 우주항공청 https://www.kasi.re.kr/kor/publication/post/newsMaterial/30071
// 2026 우주항공청 https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?plcyBrfNo=202
// 2027 우주항공청 https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?mno=sub01_01_04&plcyBrfNo=431
// 2027 관보 https://www.gwanbo.go.kr/ezpdfwebviewer/viewer.jsp?contentId=I0000000000000001782374733940000:I0000000000000001782199865342000:N:&reqSubType=dn&reqType=docData
// 2026년 5월 법령 개정(노동절·제헌절) https://www.law.go.kr/LSW/lsInfoR.do?ancYnChk=0&efYd=20260511&lsiSeq=285779

const fixed: Readonly<Record<string, string>> = {
  '01-01': '신정',
  '03-01': '3·1절',
  '05-05': '어린이날',
  '06-06': '현충일',
  '08-15': '광복절',
  '10-03': '개천절',
  '10-09': '한글날',
  '12-25': '성탄절',
}

const byDate: Readonly<Record<string, string>> = {
  '2024-02-09': '설날 연휴',
  '2024-02-10': '설날',
  '2024-02-11': '설날 연휴',
  '2024-02-12': '대체공휴일(설날)',
  '2024-04-10': '제22대 국회의원선거일',
  '2024-05-06': '대체공휴일(어린이날)',
  '2024-05-15': '부처님오신날',
  '2024-09-16': '추석 연휴',
  '2024-09-17': '추석',
  '2024-09-18': '추석 연휴',
  // 인사혁신처 공고 제2024-309호: https://www.mpm.go.kr/mpm/comm/noti/mpmNotice?cntId=834&mode=view
  '2024-10-01': '국군의 날(임시공휴일)',

  // 인사혁신처: https://www.mpm.go.kr/mpm/comm/newsPress/newsPressRelease?boardId=bbs_0000000000000029&cntId=4008&mode=view
  '2025-01-27': '임시공휴일',
  '2025-01-28': '설날 연휴',
  '2025-01-29': '설날',
  '2025-01-30': '설날 연휴',
  '2025-03-03': '대체공휴일(3·1절)',
  '2025-05-05': '부처님오신날',
  '2025-05-06': '대체공휴일(부처님오신날)',
  // 행정안전부: https://www.mois.go.kr/frt/bbs/type010/commonSelectBoardArticle.do?bbsId=BBSMSTR_000000000008&nttId=116942
  '2025-06-03': '제21대 대통령선거일(임시공휴일)',
  '2025-10-05': '추석 연휴',
  '2025-10-06': '추석',
  '2025-10-07': '추석 연휴',
  '2025-10-08': '대체공휴일(추석)',

  '2026-02-16': '설날 연휴',
  '2026-02-17': '설날',
  '2026-02-18': '설날 연휴',
  '2026-03-02': '대체공휴일(3·1절)',
  '2026-05-24': '부처님오신날',
  '2026-05-25': '대체공휴일(부처님오신날)',
  '2026-06-03': '제9회 전국동시지방선거일',
  '2026-08-17': '대체공휴일(광복절)',
  '2026-09-24': '추석 연휴',
  '2026-09-25': '추석',
  '2026-09-26': '추석 연휴',
  '2026-10-05': '대체공휴일(개천절)',

  '2027-02-06': '설날 연휴',
  '2027-02-07': '설날',
  '2027-02-08': '설날 연휴',
  '2027-02-09': '대체공휴일(설날)',
  '2027-05-03': '대체공휴일(노동절)',
  '2027-05-13': '부처님오신날',
  '2027-07-19': '대체공휴일(제헌절)',
  '2027-08-16': '대체공휴일(광복절)',
  '2027-09-14': '추석 연휴',
  '2027-09-15': '추석',
  '2027-09-16': '추석 연휴',
  '2027-10-04': '대체공휴일(개천절)',
  '2027-10-11': '대체공휴일(한글날)',
  '2027-12-27': '대체공휴일(성탄절)',
}

// https://theme.archives.go.kr/next/hangeulPolicy/holiday2013.do
export function koreanHolidayOn(iso: string): string | null {
  const year = Number(iso.slice(0, 4))
  if (year < 2013) return null
  const md = iso.slice(5)
  let regular = fixed[md] ?? null
  if (year >= 2026 && md === '05-01') regular = '노동절'
  if (year >= 2026 && md === '07-17') regular = '제헌절'
  const extra = byDate[iso] ?? null
  return regular && extra ? `${regular} · ${extra}` : regular ?? extra
}
