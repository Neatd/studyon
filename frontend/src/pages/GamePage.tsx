import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useRef, useState } from 'react'
import { toast } from 'sonner'
import { gameProfileQuery, leagueQuery, myStudiesQuery } from '@/api/queries'
import type { GameBadge, GameProfile } from '@/api/types'
import { Button, Card, EmptyState, PageHeader, PageLoader, Select } from '@/components/ui'
import { useBadgeToasts } from '@/features/game/useBadgeToasts'
import { drawWeeklyCard, minutesText, shareCanvas } from '@/features/game/shareCard'

/** 레벨·배지·주간 리그 */
export default function GamePage() {
  const { data: profile, isPending } = useQuery(gameProfileQuery)
  useBadgeToasts(profile)
  if (isPending) return <PageLoader />
  if (!profile) return <EmptyState title="정보를 불러오지 못했어요" />

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <PageHeader
        title="레벨 · 배지 · 리그"
        description="집중 1분 = 1 XP, 문제집 1회 = 5 XP + 맞힌 문제 수, 복습 카드 1장 = 1 XP. 리그는 매주 월요일에 새로 시작해요."
      />
      <LevelHero profile={profile} />
      <div className="grid gap-6 lg:grid-cols-[3fr_2fr]">
        <LeagueCard />
        <WeekCard profile={profile} />
      </div>
      <BadgeGrid badges={profile.badges} />
    </div>
  )
}

function LevelHero({ profile }: { profile: GameProfile }) {
  const { level } = profile
  return (
    <Card className="flex flex-wrap items-center gap-6 bg-gradient-to-br from-brand-600 to-violet-600 text-white">
      <div className="flex size-20 flex-col items-center justify-center rounded-3xl bg-white/15">
        <span className="text-xs font-semibold opacity-80">Lv.</span>
        <span className="-mt-1 text-3xl font-extrabold">{level.level}</span>
      </div>
      <div className="min-w-0 flex-1">
        <p className="text-xl font-bold">{level.title}</p>
        <p className="text-sm opacity-80">
          누적 {level.totalXp.toLocaleString()} XP · 최장 연속 {profile.longestStreak}일
        </p>
        <div className="mt-3 h-2.5 overflow-hidden rounded-full bg-white/25">
          <div className="h-full rounded-full bg-amber-200" style={{ width: `${profile.levelProgressPercent}%` }} />
        </div>
        <p className="mt-1.5 text-xs opacity-80">
          Lv.{level.level + 1}까지 {(level.nextLevelXp - level.totalXp).toLocaleString()} XP
        </p>
      </div>
    </Card>
  )
}

function WeekCard({ profile }: { profile: GameProfile }) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const [busy, setBusy] = useState(false)
  const { week } = profile
  const rows: [string, string][] = [
    ['XP', `${week.xp.toLocaleString()} XP`],
    ['집중', minutesText(week.focusMinutes)],
    ['공부한 날', `${week.studyDays}일 / 7일`],
    ['문제집', `${week.quizzes}회`],
    ['복습 카드', `${week.cards}장`],
  ]

  const share = async () => {
    const canvas = canvasRef.current
    if (!canvas) return
    setBusy(true)
    try {
      await document.fonts?.ready
      drawWeeklyCard(canvas, profile)
      const result = await shareCanvas(canvas, `studyon-${week.start}.png`)
      if (result === 'downloaded') toast.success('이번 주 카드를 저장했어요.')
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '카드를 만들지 못했어요.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card>
      <h2 className="font-bold">이번 주 기록</h2>
      <p className="text-xs text-slate-400">
        {week.start} ~ {week.end}
      </p>
      <dl className="mt-3 space-y-2 text-sm">
        {rows.map(([k, v]) => (
          <div key={k} className="flex justify-between">
            <dt className="text-slate-500">{k}</dt>
            <dd className="font-semibold tabular-nums">{v}</dd>
          </div>
        ))}
      </dl>
      <Button className="mt-4 w-full" onClick={share} disabled={busy}>
        📸 이번 주 카드 공유
      </Button>
      <canvas ref={canvasRef} className="hidden" aria-hidden />
    </Card>
  )
}

function LeagueCard() {
  const { data: studies } = useQuery(myStudiesQuery(0))
  const [studyId, setStudyId] = useState<number | undefined>(undefined)
  const { data: league, isPending } = useQuery(leagueQuery(studyId))
  const meOutsideTop = league?.me && !league.top.some((e) => e.me)

  return (
    <div className="overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-100">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
        <div>
          <h2 className="font-bold">🏆 주간 리그</h2>
          {league && (
            <p className="text-xs text-slate-400">
              {league.start} ~ {league.end} · {league.players}명
            </p>
          )}
        </div>
        <div className="w-44">
          <Select
            aria-label="리그 범위"
            value={studyId ?? ''}
            onChange={(e) => setStudyId(e.target.value ? Number(e.target.value) : undefined)}
          >
            <option value="">전체</option>
            {studies?.content.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </Select>
        </div>
      </div>
      {isPending ? (
        <PageLoader />
      ) : !league || league.top.length === 0 ? (
        <div className="p-5">
          <EmptyState title="이번 주 첫 XP 를 얻어보세요" description="집중 모드, 문제집, 복습 카드로 XP 를 모을 수 있어요." />
        </div>
      ) : (
        <ol className="divide-y divide-slate-100">
          {league.top.map((e) => (
            <LeagueRow key={e.memberId} rank={e.rank} nickname={e.nickname} xp={e.xp} me={e.me} />
          ))}
          {meOutsideTop && league.me && (
            <>
              <li className="px-5 py-1 text-center text-xs text-slate-300">⋯</li>
              <LeagueRow rank={league.me.rank} nickname={league.me.nickname} xp={league.me.xp} me />
            </>
          )}
        </ol>
      )}
    </div>
  )
}

function LeagueRow({ rank, nickname, xp, me }: { rank: number; nickname: string; xp: number; me: boolean }) {
  return (
    <li className={clsx('flex items-center gap-4 px-5 py-3', me && 'bg-brand-50/60')}>
      <span
        className={clsx(
          'flex size-8 shrink-0 items-center justify-center rounded-full text-sm font-bold',
          rank === 1 && 'bg-amber-100 text-amber-700',
          rank === 2 && 'bg-slate-200 text-slate-700',
          rank === 3 && 'bg-orange-100 text-orange-700',
          rank > 3 && 'text-slate-400',
        )}
      >
        {rank}
      </span>
      <span className="min-w-0 flex-1 truncate font-medium">
        {nickname}
        {me && <span className="ml-2 text-xs font-semibold text-brand-600">나</span>}
      </span>
      <span className="font-semibold tabular-nums text-slate-700">{xp.toLocaleString()} XP</span>
    </li>
  )
}

function BadgeGrid({ badges }: { badges: GameBadge[] }) {
  const earned = badges.filter((b) => b.earned).length
  return (
    <section>
      <h2 className="mb-3 font-bold">
        배지 <span className="text-sm font-medium text-slate-400">{earned} / {badges.length}</span>
      </h2>
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
        {badges.map((b) => (
          <li
            key={b.code}
            aria-label={`${b.name} ${b.earned ? '획득' : '미획득'}`}
            className={clsx('rounded-2xl border p-4', b.earned ? 'border-amber-200 bg-amber-50/60' : 'border-slate-200 bg-white')}
          >
            <div className={clsx('text-3xl', !b.earned && 'opacity-30 grayscale')}>{b.emoji}</div>
            <p className="mt-2 text-sm font-bold">{b.name}</p>
            <p className="text-xs text-slate-500">{b.description}</p>
            {b.earned ? (
              <p className="mt-2 text-xs font-semibold text-amber-700">{b.earnedAt ? `${b.earnedAt.slice(0, 10)} 획득` : '획득'}</p>
            ) : (
              <div className="mt-2 flex items-center gap-2 text-[11px] text-slate-400">
                <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                  <span className="block h-full rounded-full bg-slate-400" style={{ width: `${(b.progress / b.target) * 100}%` }} />
                </span>
                {b.progress.toLocaleString()}/{b.target.toLocaleString()}
              </div>
            )}
          </li>
        ))}
      </ul>
    </section>
  )
}
