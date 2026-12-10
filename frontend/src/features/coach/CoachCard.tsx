import { useQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useGenerateCoachReport } from '@/api/mutations'
import { coachLatestQuery } from '@/api/queries'
import type { CoachReport } from '@/api/types'
import { Badge, Button, Card } from '@/components/ui'
import { formatDateTime } from '@/lib/format'

/** AI 학습 코치: 최근 7일 기록을 분석한 주간 리포트 */
export function CoachCard() {
  const { data: report, isPending } = useQuery(coachLatestQuery)
  const generate = useGenerateCoachReport()

  const onGenerate = () =>
    generate.mutate(undefined, {
      onSuccess: (r) => toast.success(r.source === 'AI' ? 'AI 코치 리포트를 만들었어요.' : '기본 분석 리포트를 만들었어요.'),
      onError: (e) => toast.error(getErrorMessage(e)),
    })

  const remaining = report?.remainingToday
  return (
    <Card className="bg-gradient-to-br from-white to-brand-50/60">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="flex items-center gap-2 text-sm font-semibold text-slate-700">
            🤖 AI 학습 코치
            {report && <Badge tone={report.source === 'AI' ? 'brand' : 'slate'}>{report.source === 'AI' ? 'Gemini' : '기본 분석'}</Badge>}
          </p>
          <p className="mt-0.5 text-xs text-slate-500">최근 7일 집중 시간·자세·목표 기록을 분석해 다음 주 계획을 제안해요.</p>
        </div>
        <Button size="sm" onClick={onGenerate} loading={generate.isPending} disabled={remaining === 0}>
          {report ? '새로 분석하기' : '리포트 받기'}
          {remaining !== undefined && <span className="text-xs opacity-80">({remaining}회 남음)</span>}
        </Button>
      </div>

      {isPending ? null : report ? (
        <ReportBody report={report} />
      ) : (
        <p className="py-8 text-center text-sm text-slate-400">아직 리포트가 없어요. 집중 기록이 쌓이면 분석을 받아보세요.</p>
      )}
    </Card>
  )
}

function ReportBody({ report }: { report: CoachReport }) {
  return (
    <div className="mt-4">
      <p className="text-lg font-bold text-slate-900">{report.headline}</p>
      <p className="mt-1 text-sm text-slate-600">{report.summary}</p>
      <div className="mt-4 grid gap-4 sm:grid-cols-2">
        <Section title="👍 잘한 점" items={report.strengths} />
        <Section title="🔧 개선할 점" items={report.improvements} />
        <Section title="🧍 자세 조언" items={report.postureTips} />
        <Section title="📅 다음 주 계획" items={report.nextWeekPlan} />
      </div>
      <p className="mt-4 text-right text-xs text-slate-400">
        {formatDateTime(report.createdAt)} 생성{report.model && ` · ${report.model}`}
      </p>
    </div>
  )
}

function Section({ title, items }: { title: string; items: string[] }) {
  if (items.length === 0) return null
  return (
    <div className="rounded-xl bg-white/80 p-3 ring-1 ring-slate-100">
      <p className="text-sm font-semibold text-slate-700">{title}</p>
      <ul className="mt-1.5 list-disc space-y-1 pl-4 text-sm text-slate-600">
        {items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </div>
  )
}
