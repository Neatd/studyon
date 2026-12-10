/** 과목 색상 팔레트 (서버는 #RRGGBB 형식만 검증) */
export const SUBJECT_COLORS = ['#6366f1', '#f59e0b', '#10b981', '#ef4444', '#0ea5e9', '#a855f7', '#ec4899', '#64748b']

export function nextSubjectColor(used: string[]) {
  return SUBJECT_COLORS.find((c) => !used.includes(c)) ?? SUBJECT_COLORS[used.length % SUBJECT_COLORS.length]
}

/** D-day 표기: 0 → D-DAY, 3 → D-3 */
export function dDayLabel(dDay: number) {
  return dDay === 0 ? 'D-DAY' : `D-${dDay}`
}
