import type { StudyLogSummary } from '@/api/types'
import { Card } from '@/components/ui'

import { ISSUE_GUIDES } from './postureGuides'

/** 최근 7일 자세 리포트: 자세 점수 + 가장 많이 나온 자세 문제 + 교정 팁 */
export function PostureReport({ summary }: { summary: StudyLogSummary }) {
  const issues = summary.weekIssues.slice(0, 4)
  const max = Math.max(1, ...issues.map((i) => i.count))
  const top = issues[0]

  return (
    <Card>
      <div className="flex items-baseline justify-between">
        <p className="text-sm font-semibold text-slate-700">최근 7일 자세 리포트</p>
        <p className="text-xs text-slate-400">경고 횟수 기준</p>
      </div>
      {issues.length === 0 ? (
        <p className="py-10 text-center text-sm text-slate-400">
          {summary.weekPostureScore !== null ? '자세 경고가 없었어요. 훌륭해요! 👏' : '집중 모드로 공부하면 자세 리포트가 만들어져요'}
        </p>
      ) : (
        <>
          <ul className="mt-4 space-y-2.5">
            {issues.map((issue) => (
              <li key={issue.code}>
                <div className="flex justify-between text-sm">
                  <span className="text-slate-600">{issue.label}</span>
                  <span className="font-semibold tabular-nums text-slate-800">{issue.count}회</span>
                </div>
                <div className="mt-1 h-2 overflow-hidden rounded-full bg-slate-100">
                  <div className="h-full rounded-full bg-rose-400" style={{ width: `${(issue.count / max) * 100}%` }} />
                </div>
              </li>
            ))}
          </ul>
          {top && ISSUE_GUIDES[top.code] && (
            <div className="mt-4 space-y-2 rounded-lg bg-brand-50 px-3 py-2.5 text-sm text-brand-800">
              <p>💡 {ISSUE_GUIDES[top.code].tip}</p>
              <p className="text-brand-700">
                🙆 <b>{ISSUE_GUIDES[top.code].stretch.name}</b> — {ISSUE_GUIDES[top.code].stretch.how}
              </p>
            </div>
          )}
        </>
      )}
    </Card>
  )
}
