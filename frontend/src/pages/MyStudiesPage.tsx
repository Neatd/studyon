import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { myLogsQuery, myStudiesQuery } from '@/api/queries'
import { Pagination } from '@/components/Pagination'
import { StudyCard } from '@/components/StudyCard'
import { Card, EmptyState, LinkButton, PageHeader, PageLoader } from '@/components/ui'
import { formatDateTime, formatDuration } from '@/lib/format'

export default function MyStudiesPage() {
  const [page, setPage] = useState(0)
  const [logPage, setLogPage] = useState(0)
  const studies = useQuery(myStudiesQuery(page))
  const logs = useQuery(myLogsQuery(logPage))

  return (
    <div className="space-y-10">
      <section>
        <PageHeader
          title="내 스터디"
          action={
            <LinkButton to="/studies/new" variant="secondary">
              + 스터디 만들기
            </LinkButton>
          }
        />
        {studies.isPending ? (
          <PageLoader />
        ) : studies.data?.content.length ? (
          <>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {studies.data.content.map((s) => (
                <StudyCard key={s.id} study={s} />
              ))}
            </div>
            <Pagination page={page} totalPages={studies.data.totalPages} onChange={setPage} />
          </>
        ) : (
          <EmptyState
            title="가입한 스터디가 없어요"
            action={<LinkButton to="/studies">스터디 찾기</LinkButton>}
          />
        )}
      </section>

      <section>
        <h2 className="mb-3 text-lg font-bold">최근 학습 기록</h2>
        {logs.data?.content.length ? (
          <>
            <Card className="divide-y divide-slate-100 p-0">
              {logs.data.content.map((log) => (
                <div key={log.id} className="flex flex-wrap items-center justify-between gap-2 px-5 py-3.5">
                  <div>
                    <p className="font-medium">{log.studyName ?? '개인 집중'}</p>
                    <p className="text-xs text-slate-400">{formatDateTime(log.startedAt)}</p>
                  </div>
                  <div className="text-right text-sm">
                    <p className="font-semibold text-slate-800">{formatDuration(log.focusSeconds)}</p>
                    <p className="text-xs text-slate-400">
                      자세 경고 {log.postureWarnings}회{log.postureScore !== null && ` · 자세 점수 ${log.postureScore}점`}
                    </p>
                  </div>
                </div>
              ))}
            </Card>
            <Pagination page={logPage} totalPages={logs.data.totalPages} onChange={setLogPage} />
          </>
        ) : (
          <EmptyState title="아직 학습 기록이 없어요" action={<LinkButton to="/focus">집중 모드 시작</LinkButton>} />
        )}
      </section>
    </div>
  )
}
