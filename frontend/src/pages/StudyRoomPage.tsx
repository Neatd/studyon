import '@livekit/components-styles'
import { LiveKitRoom, VideoConference } from '@livekit/components-react'
import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { getErrorMessage } from '@/api/client'
import { useVideoToken } from '@/api/mutations'
import { studyQuery } from '@/api/queries'
import { EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { FocusPanel } from '@/features/focus/FocusPanel'

/**
 * 화상 스터디방
 * 1) 백엔드에서 LiveKit 입장 토큰 발급 (스터디 멤버만 가능)
 * 2) LiveKit 서버에 WebRTC 로 접속 → 스터디원들의 캠 화면
 * 3) 오른쪽 패널에서 내 집중 타이머 + 자세 감지 → 종료 시 이 스터디의 학습 기록으로 저장
 */
export default function StudyRoomPage() {
  const studyId = Number(useParams().studyId)
  const navigate = useNavigate()
  const { data: study } = useQuery(studyQuery(studyId))
  const token = useVideoToken()
  const { mutate } = token

  useEffect(() => {
    mutate(studyId)
  }, [studyId, mutate])

  if (token.isError) {
    return (
      <EmptyState
        title={getErrorMessage(token.error, '화상방에 입장할 수 없어요')}
        action={<LinkButton to={`/studies/${studyId}`}>스터디로 돌아가기</LinkButton>}
      />
    )
  }
  if (!token.data) return <PageLoader />

  return (
    <div>
      <div className="mb-4 flex items-center justify-between">
        <div>
          <Link to={`/studies/${studyId}`} className="text-sm font-medium text-brand-600 hover:underline">
            ← 스터디로
          </Link>
          <h1 className="mt-1 text-xl font-bold">{study?.name ?? '화상 스터디'}</h1>
        </div>
      </div>
      <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
        <div className="h-[70vh] overflow-hidden rounded-2xl bg-slate-900">
          <LiveKitRoom
            serverUrl={token.data.serverUrl}
            token={token.data.token}
            connect
            video
            audio={false}
            data-lk-theme="default"
            style={{ height: '100%' }}
            onDisconnected={() => navigate(`/studies/${studyId}`)}
          >
            <VideoConference />
          </LiveKitRoom>
        </div>
        {/* 캠 화면은 왼쪽 화상방에 보이므로 여기서는 미리보기를 숨기고 자세 인식만 한다 */}
        <FocusPanel studyId={studyId} showPreview={false} />
      </div>
    </div>
  )
}
