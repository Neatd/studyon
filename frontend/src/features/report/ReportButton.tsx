import { useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useReport } from '@/api/mutations'
import type { ReportReason, ReportTargetType } from '@/api/types'
import { Button, Select, Textarea } from '@/components/ui'

const REASONS: [ReportReason, string][] = [
  ['SPAM', '광고·도배'],
  ['ABUSE', '욕설·괴롭힘'],
  ['SEXUAL', '음란물'],
  ['ILLEGAL', '불법 정보'],
  ['OTHER', '기타'],
]

/** 게시글·스터디 신고 (펼쳐서 사유 선택) */
export function ReportButton({ targetType, targetId }: { targetType: ReportTargetType; targetId: number }) {
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState<ReportReason>('SPAM')
  const [detail, setDetail] = useState('')
  const report = useReport()

  const onSubmit = () =>
    report.mutate(
      { targetType, targetId, reason, detail: detail.trim() || undefined },
      {
        onSuccess: () => {
          toast.success('신고했어요. 운영자가 확인할게요.')
          setOpen(false)
          setDetail('')
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )

  if (!open) {
    return (
      <Button variant="ghost" size="sm" className="text-slate-400" onClick={() => setOpen(true)}>
        신고
      </Button>
    )
  }

  return (
    <div className="w-full space-y-2 rounded-xl bg-slate-50 p-3 sm:w-80">
      <Select value={reason} onChange={(e) => setReason(e.target.value as ReportReason)} aria-label="신고 사유">
        {REASONS.map(([code, label]) => (
          <option key={code} value={code}>
            {label}
          </option>
        ))}
      </Select>
      <Textarea
        rows={2}
        maxLength={500}
        placeholder="자세한 내용 (선택)"
        value={detail}
        onChange={(e) => setDetail(e.target.value)}
        aria-label="신고 내용"
      />
      <div className="flex justify-end gap-2">
        <Button variant="ghost" size="sm" onClick={() => setOpen(false)}>
          취소
        </Button>
        <Button size="sm" onClick={onSubmit} loading={report.isPending}>
          신고하기
        </Button>
      </div>
    </div>
  )
}
