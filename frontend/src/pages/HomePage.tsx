import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { feedQuery, logSummaryQuery, myStudiesQuery } from '@/api/queries'
import type { StudyLogSummary } from '@/api/types'
import { StudyCard } from '@/components/StudyCard'
import { CoachCard } from '@/features/coach/CoachCard'
import { LevelCard } from '@/features/game/LevelCard'
import { GoalCard } from '@/features/goal/GoalCard'
import { ReviewCard } from '@/features/notebook/ReviewCard'
import { TodayPlanCard } from '@/features/planner/TodayPlanCard'
import { StudyingNow } from '@/features/presence/StudyingNow'
import { RecommendedStudies } from '@/features/recommend/RecommendedStudies'
import { ExamCard } from '@/features/subject/ExamCard'
import { SubjectStatsCard } from '@/features/subject/SubjectStatsCard'
import { PostureReport } from '@/features/posture/PostureReport'
import { Card, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { formatDateTime, formatDuration, weekdayLabel } from '@/lib/format'
import { usePendingLogs } from '@/features/offline/hooks'
import { useAuthStore } from '@/stores/auth'

export default function HomePage() {
  const status = useAuthStore((s) => s.status)
  if (status === 'loading') return <PageLoader />
  if (status === 'offline') return <OfflineHome />
  return status === 'authenticated' ? <Dashboard /> : <Landing />
}

/** 연결 없이 연 경우: 서버가 필요한 대시보드 대신, 되는 것(집중 모드)과 보관 중인 기록 */
function OfflineHome() {
  const member = useAuthStore((s) => s.member)
  const pending = usePendingLogs(member?.id)
  return (
    <section className="mx-auto max-w-md py-12 text-center">
      <p className="text-4xl">📴</p>
      <h1 className="mt-3 text-xl font-bold">{member?.nickname}님, 지금은 오프라인이에요</h1>
      <p className="mt-2 text-sm text-slate-500">
        집중 타이머와 자세 알림은 인터넷 없이도 돼요. 기록은 이 기기에 보관했다가 연결되면 자동으로 올려요.
      </p>
      {pending > 0 && <p className="mt-3 text-sm font-semibold text-brand-700">보관 중인 집중 기록 {pending}개</p>}
      <LinkButton to="/focus" size="lg" className="mt-6">
        집중 모드 시작
      </LinkButton>
    </section>
  )
}

function Landing() {
  return (
    <section className="py-12 text-center sm:py-20">
      <p className="text-sm font-semibold text-brand-600">자세 교정 캠스터디</p>
      <StudyingNow className="mt-3" />
      <h1 className="mt-3 text-4xl font-extrabold tracking-tight text-slate-900 sm:text-5xl">
        같이 공부하고,
        <br />
        자세까지 챙겨요
      </h1>
      <p className="mx-auto mt-5 max-w-xl text-slate-500">
        스터디원과 화상으로 함께 공부하는 동안 AI가 자세를 실시간으로 확인해요. 영상은 서버로 보내지 않고 내
        브라우저 안에서만 분석해요.
      </p>
      <div className="mt-8 flex justify-center gap-3">
        <LinkButton to="/signup" size="lg">
          무료로 시작하기
        </LinkButton>
        <LinkButton to="/studies" size="lg" variant="secondary">
          스터디 둘러보기
        </LinkButton>
      </div>
      <div className="mx-auto mt-16 grid max-w-4xl gap-4 text-left sm:grid-cols-3">
        {[
          ['🎥', '화상 스터디', '스터디원과 실시간 캠스터디 (LiveKit WebRTC)'],
          ['🧍', '실시간 자세 감지', 'MediaPipe Pose 로 거북목·기울어짐을 알려줘요'],
          ['🏆', '집중 랭킹', '집중 시간을 기록하고 스터디끼리 경쟁해요'],
        ].map(([icon, title, desc]) => (
          <Card key={title}>
            <div className="text-2xl">{icon}</div>
            <p className="mt-2 font-bold">{title}</p>
            <p className="mt-1 text-sm text-slate-500">{desc}</p>
          </Card>
        ))}
      </div>
    </section>
  )
}

function Dashboard() {
  const member = useAuthStore((s) => s.member)
  const summary = useQuery(logSummaryQuery)
  const myStudies = useQuery(myStudiesQuery(0))
  const feed = useQuery(feedQuery)

  return (
    <div className="space-y-10">
      <section>
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold">안녕하세요, {member?.nickname}님 👋</h1>
            <p className="mt-1 flex flex-wrap items-center gap-2 text-sm text-slate-500">
              오늘의 집중 기록이에요. <StudyingNow />
            </p>
          </div>
          <LinkButton to="/focus">집중 모드 시작</LinkButton>
        </div>
        <div className="mt-5 space-y-4">
          <GoalCard />
          <LevelCard />
        </div>
        <div className="mt-4 grid grid-cols-2 gap-4 lg:grid-cols-4">
          <StatCard label="오늘 집중 시간" value={formatDuration(summary.data?.todayFocusSeconds ?? 0)} />
          <StatCard
            label="오늘 자세 점수"
            value={scoreText(summary.data?.todayPostureScore)}
            sub={`경고 ${summary.data?.todayPostureWarnings ?? 0}회`}
          />
          <StatCard label="최근 7일 집중" value={formatDuration(summary.data?.weekFocusSeconds ?? 0)} />
          <StatCard label="최근 7일 자세 점수" value={scoreText(summary.data?.weekPostureScore)} />
        </div>
        {summary.data && (
          <div className="mt-4 grid gap-4 lg:grid-cols-[3fr_2fr]">
            <WeeklyChart daily={summary.data.daily} />
            <PostureReport summary={summary.data} />
          </div>
        )}
        <div className="mt-4 grid gap-4 lg:grid-cols-[3fr_2fr]">
          <SubjectStatsCard />
          <ExamCard />
        </div>
        <div className="mt-4 grid gap-4 lg:grid-cols-2">
          <TodayPlanCard />
          <ReviewCard />
        </div>
        <div className="mt-4">
          <CoachCard />
        </div>
      </section>

      <section>
        <SectionTitle title="내 스터디" to="/my/studies" />
        {myStudies.data?.content.length ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {myStudies.data.content.slice(0, 4).map((s) => (
              <StudyCard key={s.id} study={s} />
            ))}
          </div>
        ) : (
          <EmptyState
            title="아직 가입한 스터디가 없어요"
            action={
              <LinkButton to="/studies" variant="secondary">
                스터디 찾아보기
              </LinkButton>
            }
          />
        )}
      </section>

      <div className="grid gap-8 lg:grid-cols-2">
        <section>
          <SectionTitle title="내 스터디 새 글" />
          <Card className="divide-y divide-slate-100 p-0">
            {feed.data?.content.length ? (
              feed.data.content.map((post) => (
                <Link key={post.id} to={`/posts/${post.id}`} className="block px-5 py-3.5 hover:bg-slate-50">
                  <p className="text-xs font-medium text-brand-600">{post.studyName}</p>
                  <p className="mt-0.5 line-clamp-1 font-medium">{post.title}</p>
                  <p className="mt-0.5 text-xs text-slate-400">
                    {post.author.nickname} · {formatDateTime(post.createdAt)}
                  </p>
                </Link>
              ))
            ) : (
              <p className="px-5 py-10 text-center text-sm text-slate-400">새 글이 없어요</p>
            )}
          </Card>
        </section>
        <section>
          <SectionTitle title="나에게 맞는 스터디" to="/studies" />
          <RecommendedStudies compact />
        </section>
      </div>
    </div>
  )
}

function scoreText(score: number | null | undefined) {
  return score === null || score === undefined ? '-' : `${score}점`
}

function StatCard({ label, value, sub }: { label: string; value: string; sub?: string }) {
  return (
    <Card>
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-bold text-slate-900">{value}</p>
      {sub && <p className="mt-0.5 text-xs text-slate-400">{sub}</p>}
    </Card>
  )
}

function WeeklyChart({ daily }: { daily: StudyLogSummary['daily'] }) {
  const max = Math.max(3600, ...daily.map((d) => d.focusSeconds))
  return (
    <Card>
      <div className="flex items-center justify-between">
        <p className="text-sm font-semibold text-slate-700">최근 7일 집중 시간</p>
        <Link to="/report" className="text-xs font-semibold text-brand-600 hover:text-brand-700">
          학습 분석 →
        </Link>
      </div>
      <div className="mt-4 flex h-36 items-end gap-3">
        {daily.map((d) => (
          <div key={d.date} className="flex flex-1 flex-col items-center gap-2">
            <div className="flex w-full flex-1 items-end">
              <div
                className="w-full rounded-t-lg bg-brand-500/80 transition-all"
                style={{ height: `${Math.max(2, (d.focusSeconds / max) * 100)}%` }}
                title={`${formatDuration(d.focusSeconds)} · 자세 경고 ${d.postureWarnings}회${d.postureScore !== null ? ` · 자세 ${d.postureScore}점` : ''}`}
              />
            </div>
            <span className="text-xs text-slate-400">{weekdayLabel(d.date)}</span>
          </div>
        ))}
      </div>
    </Card>
  )
}

function SectionTitle({ title, to }: { title: string; to?: string }) {
  return (
    <div className="mb-3 flex items-center justify-between">
      <h2 className="text-lg font-bold">{title}</h2>
      {to && (
        <Link to={to} className="text-sm text-slate-500 hover:text-brand-600">
          전체보기 →
        </Link>
      )}
    </div>
  )
}
