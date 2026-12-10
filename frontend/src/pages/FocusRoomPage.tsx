import { useQuery } from '@tanstack/react-query'
import { logSummaryQuery } from '@/api/queries'
import { Card, PageHeader } from '@/components/ui'
import { FocusPanel } from '@/features/focus/FocusPanel'
import { formatDuration } from '@/lib/format'

export default function FocusRoomPage() {
  const { data: summary } = useQuery(logSummaryQuery)

  return (
    <div>
      <PageHeader title="집중 모드" description="혼자 공부할 때도 타이머와 자세 알림을 켜두세요." />
      <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <FocusPanel />
        <div className="space-y-4">
          <Card>
            <p className="text-sm text-slate-500">오늘 집중 시간</p>
            <p className="mt-1 text-2xl font-bold">{formatDuration(summary?.todayFocusSeconds ?? 0)}</p>
            <p className="mt-3 text-sm text-slate-500">오늘 자세 경고</p>
            <p className="mt-1 text-2xl font-bold">{summary?.todayPostureWarnings ?? 0}회</p>
          </Card>
          <Card>
            <p className="font-semibold">자세 인식 팁</p>
            <ul className="mt-2 list-disc space-y-1 pl-4 text-sm text-slate-500">
              <li>얼굴과 양쪽 어깨가 화면에 모두 보이게 앉아주세요.</li>
              <li>바르게 앉은 상태에서 &ldquo;지금 자세를 기준으로&rdquo;를 누르면 내 체형에 맞게 판정해요.</li>
              <li>나쁜 자세가 3초 이상 이어지면 경고가 울려요.</li>
              <li>영상은 서버로 전송되지 않아요.</li>
            </ul>
          </Card>
        </div>
      </div>
    </div>
  )
}
