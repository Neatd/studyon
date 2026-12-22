import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useResolveReport } from '@/api/mutations'
import { adminMeQuery, adminReportsQuery, adminStatsQuery } from '@/api/queries'
import type { AdminDailyStat, ReportStatus } from '@/api/types'
import { Pagination } from '@/components/Pagination'
import { Badge, Button, Card, EmptyState, PageHeader, PageLoader } from '@/components/ui'
import { ProductPanel } from '@/features/admin/ProductPanel'
import { SystemPanel } from '@/features/admin/SystemPanel'
import { formatDateTime } from '@/lib/format'

/** 운영자 화면: 핵심 지표 + 신고 처리 (ADMIN_EMAILS 로 지정한 계정만) */
export default function AdminPage() {
  const { data: isAdmin, isPending } = useQuery(adminMeQuery)
  if (isPending) return <PageLoader />
  if (!isAdmin) return <EmptyState title="운영자만 볼 수 있는 화면이에요" />

  return (
    <div className="space-y-8">
      <PageHeader title="운영" description="서비스 지표, 제품 지표(재방문·퍼널), 시스템 상태, 신고를 확인해요." />
      <StatsSection />
      <ProductPanel />
      <SystemPanel />
      <ReportsSection />
    </div>
  )
}

function StatsSection() {
  const { data: stats } = useQuery(adminStatsQuery)
  if (!stats) return null
  const kpis: [string, string, string?][] = [
    ['전체 회원', stats.members.toLocaleString()],
    ['주간 활성 (로그인)', stats.weeklyActiveMembers.toLocaleString(), `${Math.round((stats.weeklyActiveMembers / Math.max(1, stats.members)) * 100)}%`],
    ['오늘 공부한 사람', stats.todayLearners.toLocaleString()],
    ['1인 평균 집중 (7일)', `${stats.avgFocusMinutesPerLearner7d}분/일`],
    ['스터디', stats.studies.toLocaleString()],
    ['게시글', stats.posts.toLocaleString()],
    ['집중 세션', stats.studyLogs.toLocaleString()],
    ['처리할 신고', stats.openReports.toLocaleString()],
  ]
  return (
    <section className="space-y-4">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {kpis.map(([label, value, sub]) => (
          <Card key={label} className="p-4">
            <p className="text-xs text-slate-500">{label}</p>
            <p className={clsx('mt-1 text-2xl font-bold', label === '처리할 신고' && stats.openReports > 0 && 'text-rose-600')}>
              {value}
            </p>
            {sub && <p className="text-xs text-slate-400">{sub}</p>}
          </Card>
        ))}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <DailyBars title="최근 14일 가입" daily={stats.daily} pick={(d) => d.signups} unit="명" color="bg-brand-500" />
        <DailyBars title="최근 14일 공부한 사람" daily={stats.daily} pick={(d) => d.learners} unit="명" color="bg-emerald-500" />
      </div>
    </section>
  )
}

function DailyBars({
  title,
  daily,
  pick,
  unit,
  color,
}: {
  title: string
  daily: AdminDailyStat[]
  pick: (d: AdminDailyStat) => number
  unit: string
  color: string
}) {
  const max = Math.max(1, ...daily.map(pick))
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">{title}</p>
      <div className="mt-4 flex h-32 items-end gap-1.5">
        {daily.map((d) => (
          <div key={d.date} className="group flex flex-1 flex-col items-center gap-1" title={`${d.date}: ${pick(d)}${unit}`}>
            <span className="text-[10px] text-slate-400 opacity-0 group-hover:opacity-100">{pick(d)}</span>
            <div className={clsx('w-full rounded-t', color)} style={{ height: `${(pick(d) / max) * 100}%`, minHeight: pick(d) ? 4 : 1 }} />
          </div>
        ))}
      </div>
      <div className="mt-1 flex justify-between text-[10px] text-slate-400">
        <span>{daily[0]?.date.slice(5)}</span>
        <span>오늘</span>
      </div>
    </Card>
  )
}

const STATUS_TABS: [ReportStatus, string][] = [
  ['OPEN', '처리 대기'],
  ['HIDDEN', '숨김 처리'],
  ['DISMISSED', '문제없음'],
]

function ReportsSection() {
  const [status, setStatus] = useState<ReportStatus>('OPEN')
  const [page, setPage] = useState(0)
  const { data } = useQuery(adminReportsQuery(status, page))
  const resolve = useResolveReport()

  const onResolve = (id: number, action: 'HIDE' | 'DISMISS') =>
    resolve.mutate(
      { id, action },
      {
        onSuccess: ({ resolved }) => toast.success(`${action === 'HIDE' ? '숨김' : '문제없음'} 처리했어요 (신고 ${resolved}건).`),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )

  return (
    <section className="space-y-3">
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-bold">신고</h2>
        <div className="flex gap-1">
          {STATUS_TABS.map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => {
                setStatus(key)
                setPage(0)
              }}
              className={clsx(
                'rounded-full px-3 py-1 text-xs font-semibold',
                status === key ? 'bg-slate-900 text-white' : 'text-slate-500 hover:bg-slate-100',
              )}
            >
              {label}
            </button>
          ))}
        </div>
      </div>
      <Card className="divide-y divide-slate-100 p-0">
        {data?.content.length ? (
          data.content.map((r) => (
            <div key={r.id} className="flex flex-wrap items-start gap-3 px-5 py-4">
              <div className="min-w-0 flex-1 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone="slate">{r.targetType === 'POST' ? '게시글' : '스터디'}</Badge>
                  <Badge tone="amber">{r.reasonLabel}</Badge>
                  {r.targetHidden && <Badge tone="slate">숨겨짐</Badge>}
                  {r.openReportsOnTarget > 1 && <span className="text-xs font-semibold text-rose-600">누적 {r.openReportsOnTarget}건</span>}
                </div>
                {r.targetLink ? (
                  <Link to={r.targetLink} className="block truncate font-medium hover:underline">
                    {r.targetTitle}
                  </Link>
                ) : (
                  <p className="truncate font-medium text-slate-400">{r.targetTitle}</p>
                )}
                {r.detail && <p className="text-sm text-slate-600">“{r.detail}”</p>}
                <p className="text-xs text-slate-400">
                  {r.reporterNickname} · {formatDateTime(r.createdAt)}
                </p>
              </div>
              {r.status === 'OPEN' && !r.targetDeleted && (
                <div className="flex gap-2">
                  <Button size="sm" variant="secondary" onClick={() => onResolve(r.id, 'DISMISS')} loading={resolve.isPending && resolve.variables?.id === r.id && resolve.variables.action === 'DISMISS'}>
                    문제없음
                  </Button>
                  <Button size="sm" className="bg-rose-600 hover:bg-rose-700" onClick={() => onResolve(r.id, 'HIDE')} loading={resolve.isPending && resolve.variables?.id === r.id && resolve.variables.action === 'HIDE'}>
                    숨기기
                  </Button>
                </div>
              )}
            </div>
          ))
        ) : (
          <p className="px-5 py-10 text-center text-sm text-slate-400">신고가 없어요</p>
        )}
      </Card>
      {data && data.totalPages > 1 && <Pagination page={page} totalPages={data.totalPages} onChange={setPage} />}
    </section>
  )
}
