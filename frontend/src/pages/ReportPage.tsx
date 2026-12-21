import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import type { ReactNode } from 'react'
import { analyticsQuery } from '@/api/queries'
import type { Insight, LearningReport, WeekStat, WeeklyReport } from '@/api/types'
import { Card, EmptyState, LinkButton, PageHeader, PageLoader } from '@/components/ui'
import { BarChart, Heatmap } from '@/features/analytics/charts'
import { formatDuration } from '@/lib/format'

const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일']
const min = (m: number) => formatDuration(m * 60)
const md = (iso: string) => `${Number(iso.slice(5, 7))}.${Number(iso.slice(8, 10))}`

/** 학습 분석 리포트: 지난주 리포트 · 인사이트 · 시간대/요일/세션 길이/과목 패턴 · 5주 추이 */
export default function ReportPage() {
  const { data: report, isPending, isError } = useQuery(analyticsQuery)
  if (isPending) return <PageLoader />
  if (isError || !report) return <EmptyState title="리포트를 불러오지 못했어요" />

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <PageHeader
        title="학습 분석"
        description={`최근 4주(${md(report.from)} ~ ${md(report.to)}) 집중 ${min(report.totalMinutes)} · 세션 ${report.sessions}개. 매주 월요일 아침에 지난주 리포트를 알려드려요.`}
      />
      {report.sessions === 0 && report.weekly.focusMinutes === 0 ? (
        <EmptyState
          title="아직 분석할 기록이 없어요"
          description="집중 모드로 공부하면 시간대·요일·자세 패턴과 주간 리포트가 여기에 쌓여요."
          action={<LinkButton to="/focus">집중 모드 시작</LinkButton>}
        />
      ) : (
        <>
          <WeeklyCard weekly={report.weekly} />
          {report.insights.length > 0 && <Insights insights={report.insights} />}
          <TimePatterns report={report} />
          <div className="grid gap-6 lg:grid-cols-2">
            <SessionLengths report={report} />
            <Subjects report={report} />
          </div>
          <Trends weeks={report.weeks} />
        </>
      )}
    </div>
  )
}

function Delta({ value, unit = '%', invert = false }: { value: number | null; unit?: string; invert?: boolean }) {
  if (value === null || value === 0) return null
  const good = invert ? value < 0 : value > 0
  return (
    <span className={clsx('ml-1.5 text-xs font-semibold', good ? 'text-emerald-600' : 'text-rose-600')}>
      {value > 0 ? '▲' : '▼'} {Math.abs(value)}
      {unit}
    </span>
  )
}

function WeeklyCard({ weekly: w }: { weekly: WeeklyReport }) {
  const postureDelta = w.postureScore !== null && w.previousPostureScore !== null ? w.postureScore - w.previousPostureScore : null
  const stats: [string, ReactNode][] = [
    ['공부한 날', `${w.studyDays}일 / 7일`],
    ['목표 달성', `${w.goalDays}일`],
    ['평균 세션', w.sessions ? min(w.averageSessionMinutes) : '—'],
    [
      '자세 점수',
      w.postureScore === null ? (
        '—'
      ) : (
        <>
          {w.postureScore}점<Delta value={postureDelta} unit="점" />
        </>
      ),
    ],
    ['문제집 정답률', w.quizPercent === null ? '—' : `${w.quizPercent}%`],
    ['복습 카드', `${w.reviews}장`],
  ]
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-sm font-semibold text-brand-700">
            📊 지난주 리포트 · {md(w.start)} ~ {md(w.end)}
          </p>
          <p className="mt-1 text-3xl font-extrabold">
            {min(w.focusMinutes)}
            <Delta value={w.changePercent} />
          </p>
          <p className="mt-1 text-sm text-slate-500">
            그 전주 {min(w.previousFocusMinutes)}
            {w.bestDay && ` · 가장 많이 한 날 ${w.bestDay}요일`}
            {w.topSubject && ` · 가장 많이 한 과목 ${w.topSubject}`}
          </p>
        </div>
        <div className="w-full sm:w-64">
          <BarChart
            caption="지난주 요일별 집중 시간"
            height={72}
            format={min}
            data={w.dailyMinutes.map((m, i) => ({ key: i, label: WEEKDAYS[i], value: m, highlight: WEEKDAYS[i] === w.bestDay }))}
          />
        </div>
      </div>
      <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        {stats.map(([k, v]) => (
          <div key={k} className="rounded-xl bg-slate-50 px-3 py-2.5">
            <dt className="text-xs text-slate-500">{k}</dt>
            <dd className="mt-0.5 font-bold tabular-nums">{v}</dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}

function Insights({ insights }: { insights: Insight[] }) {
  return (
    <section aria-label="인사이트">
      <h2 className="mb-3 font-bold">이렇게 공부하고 있어요</h2>
      <ul className="grid gap-3 md:grid-cols-2">
        {insights.map((i) => (
          <li
            key={i.title}
            className={clsx(
              'rounded-2xl border p-4',
              i.tone === 'good' && 'border-emerald-200 bg-emerald-50/50',
              i.tone === 'warn' && 'border-amber-200 bg-amber-50/50',
              i.tone === 'info' && 'border-slate-200 bg-white',
            )}
          >
            <p className="font-semibold">
              <span className="mr-1.5">{i.emoji}</span>
              {i.title}
            </p>
            <p className="mt-1 text-sm text-slate-600">{i.detail}</p>
          </li>
        ))}
      </ul>
    </section>
  )
}

function TimePatterns({ report }: { report: LearningReport }) {
  const rated = report.hours.filter((h) => h.focusRate !== null)
  return (
    <Card>
      <h2 className="font-bold">언제 공부하나요</h2>
      <p className="text-xs text-slate-400">세션이 걸친 시간마다 나눠 담았어요. 23:30~00:30 세션은 23시와 0시에 30분씩.</p>
      <div className="mt-4">
        <Heatmap minutes={report.heatmap.minutes} max={report.heatmap.max} labels={WEEKDAYS} />
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <div>
          <h3 className="mb-2 text-sm font-semibold text-slate-600">시간대별 집중 시간</h3>
          <BarChart
            caption="시간대별 집중 시간"
            every={3}
            format={min}
            data={report.hours.map((h) => ({ key: h.hour, label: String(h.hour), value: h.focusMinutes, tip: `${h.hour}시 · ${min(h.focusMinutes)}` }))}
          />
        </div>
        <div>
          <h3 className="mb-2 text-sm font-semibold text-slate-600">요일별 집중 시간</h3>
          <BarChart
            caption="요일별 집중 시간"
            format={min}
            data={report.weekdays.map((d) => ({
              key: d.weekday,
              label: d.label,
              value: d.focusMinutes,
              tip: `${d.label}요일 · ${min(d.focusMinutes)} · ${d.days}번 중 ${d.studyDays}번 공부`,
            }))}
          />
        </div>
      </div>
      {rated.length > 0 && (
        <div className="mt-6">
          <h3 className="mb-2 text-sm font-semibold text-slate-600">시간대별 집중률 · 자세 점수</h3>
          <p className="mb-2 text-xs text-slate-400">그 시간에 1시간 이상 앉아 있었던 시간대만. 집중률 = 집중한 시간 ÷ 앉아 있던 시간</p>
          <div className="flex flex-wrap gap-2">
            {rated.map((h) => (
              <div key={h.hour} className="rounded-xl bg-slate-50 px-3 py-2 text-center">
                <p className="text-xs text-slate-500">{h.hour}시</p>
                <p className="font-bold tabular-nums">{h.focusRate}%</p>
                <p className="text-[11px] text-slate-400">{h.postureScore === null ? '자세 —' : `자세 ${h.postureScore}`}</p>
              </div>
            ))}
          </div>
        </div>
      )}
    </Card>
  )
}

function SessionLengths({ report }: { report: LearningReport }) {
  const rows = report.lengths
  return (
    <Card>
      <h2 className="font-bold">세션 길이별 집중 · 자세</h2>
      <p className="text-xs text-slate-400">어느 길이에서 흐트러지는지 보여줘요.</p>
      <table className="mt-3 w-full text-sm">
        <thead>
          <tr className="text-left text-xs text-slate-400">
            <th className="py-1 font-medium">길이</th>
            <th className="py-1 font-medium">세션</th>
            <th className="w-1/3 py-1 font-medium">집중률</th>
            <th className="w-1/3 py-1 font-medium">자세 점수</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((l) => (
            <tr key={l.label} className="border-t border-slate-100">
              <td className="py-2 text-slate-600">{l.label}</td>
              <td className="py-2 tabular-nums text-slate-500">{l.sessions}</td>
              <td className="py-2 pr-4">
                <Meter value={l.focusRate} />
              </td>
              <td className="py-2">
                <Meter value={l.postureScore} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {report.issues.length > 0 && (
        <p className="mt-3 text-xs text-slate-500">
          자주 나온 자세 문제: {report.issues.map((i) => `${i.label} ${i.count}회`).join(' · ')}
        </p>
      )}
    </Card>
  )
}

function Meter({ value }: { value: number | null }) {
  if (value === null) return <span className="text-xs text-slate-300">—</span>
  return (
    <span className="flex items-center gap-2">
      <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
        <span className="block h-full rounded-full bg-brand-500" style={{ width: `${value}%` }} />
      </span>
      <span className="w-8 text-right text-xs font-semibold tabular-nums">{value}</span>
    </span>
  )
}

function Subjects({ report }: { report: LearningReport }) {
  const max = Math.max(1, ...report.subjects.flatMap((s) => [s.minutes, s.previousMinutes]))
  return (
    <Card>
      <h2 className="font-bold">과목별 (최근 4주 vs 이전 4주)</h2>
      <div className="mt-1 flex gap-3 text-[11px] text-slate-500">
        <span className="flex items-center gap-1">
          <span className="size-2.5 rounded-sm bg-brand-500" /> 최근 4주
        </span>
        <span className="flex items-center gap-1">
          <span className="size-2.5 rounded-sm bg-slate-300" /> 이전 4주
        </span>
      </div>
      {report.subjects.length === 0 ? (
        <p className="mt-4 text-sm text-slate-400">과목별 기록이 없어요.</p>
      ) : (
        <ul className="mt-3 space-y-3">
          {report.subjects.map((s) => (
            <li key={s.subjectId ?? 'none'}>
              <div className="flex items-center justify-between text-sm">
                <span className="flex items-center gap-1.5 font-medium">
                  <span className="size-2.5 rounded-full" style={{ background: s.color ?? '#94a3b8' }} />
                  {s.name}
                </span>
                <span className="text-xs tabular-nums text-slate-500">
                  {min(s.minutes)} ({s.sharePercent}%) · 이전 {min(s.previousMinutes)}
                </span>
              </div>
              <div className="mt-1 space-y-[2px]">
                <div className="h-2 rounded-r-[4px] bg-brand-500" style={{ width: `${(s.minutes / max) * 100}%` }} />
                <div className="h-2 rounded-r-[4px] bg-slate-300" style={{ width: `${(s.previousMinutes / max) * 100}%` }} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

function Trends({ weeks }: { weeks: WeekStat[] }) {
  const label = (w: WeekStat) => (w.current ? '이번 주' : md(w.start))
  const charts: { title: string; caption: string; value: (w: WeekStat) => number | null; format: (v: number) => string; max?: number }[] = [
    { title: '집중 시간', caption: '주별 집중 시간', value: (w) => w.focusMinutes, format: min },
    { title: '자세 점수', caption: '주별 자세 점수', value: (w) => w.postureScore, format: (v) => `${v}점`, max: 100 },
    { title: '문제집 정답률', caption: '주별 문제집 정답률', value: (w) => w.quizPercent, format: (v) => `${v}%`, max: 100 },
    { title: '복습 카드 기억률', caption: '주별 복습 카드 기억률', value: (w) => w.recallPercent, format: (v) => `${v}%`, max: 100 },
  ]
  return (
    <Card>
      <h2 className="font-bold">5주 추이</h2>
      <div className="mt-4 grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
        {charts.map((c) => (
          <div key={c.title}>
            <h3 className="mb-2 text-sm font-semibold text-slate-600">{c.title}</h3>
            <BarChart
              caption={c.caption}
              height={90}
              max={c.max}
              format={c.format}
              data={weeks.map((w) => ({ key: w.start, label: label(w), value: c.value(w), highlight: w.current }))}
            />
          </div>
        ))}
      </div>
    </Card>
  )
}
