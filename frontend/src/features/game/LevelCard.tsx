import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { gameProfileQuery } from '@/api/queries'
import { Card } from '@/components/ui'
import { useBadgeToasts } from './useBadgeToasts'

/** 대시보드: 레벨·XP 진행률·이번 주 리그 순위 */
export function LevelCard() {
  const { data: profile } = useQuery(gameProfileQuery)
  useBadgeToasts(profile)
  if (!profile) return null
  const { level, week } = profile
  const earned = profile.badges.filter((b) => b.earned)

  return (
    <Card className="flex flex-wrap items-center gap-5">
      <div className="flex size-14 shrink-0 flex-col items-center justify-center rounded-2xl bg-gradient-to-br from-brand-500 to-violet-600 text-white">
        <span className="text-[10px] font-semibold opacity-80">Lv.</span>
        <span className="-mt-1 text-xl font-extrabold">{level.level}</span>
      </div>
      <div className="min-w-0 flex-1">
        <p className="font-bold">
          {level.title} <span className="ml-1 text-sm font-medium text-slate-400">{level.totalXp.toLocaleString()} XP</span>
        </p>
        <div className="mt-1.5 flex items-center gap-2 text-xs text-slate-500">
          <span
            className="h-2 w-40 overflow-hidden rounded-full bg-slate-100"
            role="progressbar"
            aria-label="다음 레벨까지"
            aria-valuenow={profile.levelProgressPercent}
          >
            <span className="block h-full rounded-full bg-brand-500" style={{ width: `${profile.levelProgressPercent}%` }} />
          </span>
          다음 레벨까지 {(level.nextLevelXp - level.totalXp).toLocaleString()} XP
        </div>
        <p className="mt-1.5 text-sm text-slate-500">
          이번 주 <b className="text-slate-700">{week.xp.toLocaleString()} XP</b>
          {week.globalRank && ` · 리그 ${week.globalRank}위 / ${week.players}명`}
          {earned.length > 0 && <span className="ml-2">{earned.slice(-5).map((b) => b.emoji).join(' ')}</span>}
        </p>
      </div>
      <Link to="/game" className="text-sm font-semibold text-brand-600 hover:text-brand-700">
        배지·리그 보기 →
      </Link>
    </Card>
  )
}
