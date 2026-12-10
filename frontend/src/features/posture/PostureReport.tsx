import type { StudyLogSummary } from '@/api/types'
import { Card } from '@/components/ui'
import type { PostureIssue } from './postureRules'

/** 자세 문제별 교정 팁 */
const TIPS: Record<PostureIssue, string> = {
  SHOULDER_TILT: '한쪽 팔로 턱을 괴거나 다리를 꼬지 않았는지 확인해요.',
  HEAD_TILT: '모니터가 정면에 오도록 위치를 맞춰요.',
  HEAD_SIDE: '모니터와 키보드를 몸 정면에 두세요.',
  HEAD_DOWN: '모니터 윗부분이 눈높이에 오게 올리고, 턱을 살짝 당겨요.',
  TOO_CLOSE: '화면과 50~70cm 정도 거리를 두세요.',
  SLOUCH: '엉덩이를 의자 깊숙이 넣고 등받이에 기대요.',
}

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
          {top && (
            <p className="mt-4 rounded-lg bg-brand-50 px-3 py-2 text-sm text-brand-700">
              💡 {TIPS[top.code]}
            </p>
          )}
        </>
      )}
    </Card>
  )
}
