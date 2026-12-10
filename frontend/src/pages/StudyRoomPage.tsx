import '@livekit/components-styles'
import {
  ControlBar,
  GridLayout,
  LiveKitRoom,
  ParticipantTile,
  RoomAudioRenderer,
  useLocalParticipant,
  useTracks,
} from '@livekit/components-react'
import { useQuery } from '@tanstack/react-query'
import { Track } from 'livekit-client'
import { useCallback, useEffect } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { getErrorMessage } from '@/api/client'
import { useVideoToken } from '@/api/mutations'
import { studyQuery } from '@/api/queries'
import { EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { FocusPanel, type FocusState } from '@/features/focus/FocusPanel'
import { RoomSidebar } from '@/features/room/RoomSidebar'

/**
 * 화상 스터디방
 * 1) 백엔드에서 LiveKit 입장 토큰 발급 (스터디 멤버만 가능)
 * 2) LiveKit 서버에 WebRTC 로 접속 → 스터디원들의 캠 화면
 * 3) 내 집중 타이머 + 자세 감지 → 상태(집중/휴식, 자세 좋음/주의)를 스터디원에게 공유
 * 4) 채팅, 종료 시 이 스터디의 학습 기록으로 저장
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
    <LiveKitRoom
      serverUrl={token.data.serverUrl}
      token={token.data.token}
      connect
      video
      audio={false}
      data-lk-theme="default"
      onDisconnected={() => navigate(`/studies/${studyId}`)}
      style={{ background: 'transparent' }}
    >
      <div className="mb-4">
        <Link to={`/studies/${studyId}`} className="text-sm font-medium text-brand-600 hover:underline">
          ← 스터디로
        </Link>
        <h1 className="mt-1 text-xl font-bold text-slate-900">{study?.name ?? '화상 스터디'}</h1>
      </div>
      <div className="grid gap-6 xl:grid-cols-[1fr_340px]">
        <div className="space-y-6">
          <VideoStage />
          {/* 캠 화면은 위 화상방에 보이므로 여기서는 미리보기를 숨기고 자세 인식만 한다 */}
          <RoomFocusPanel studyId={studyId} />
        </div>
        <RoomSidebar />
      </div>
      <RoomAudioRenderer />
    </LiveKitRoom>
  )
}

function VideoStage() {
  const tracks = useTracks(
    [
      { source: Track.Source.Camera, withPlaceholder: true },
      { source: Track.Source.ScreenShare, withPlaceholder: false },
    ],
    { onlySubscribed: false },
  )
  return (
    <div className="flex h-[60vh] flex-col overflow-hidden rounded-2xl bg-slate-900">
      <div className="min-h-0 flex-1">
        <GridLayout tracks={tracks} style={{ height: '100%' }}>
          <ParticipantTile />
        </GridLayout>
      </div>
      <ControlBar controls={{ chat: false, settings: false }} variation="minimal" />
    </div>
  )
}

/** 내 집중/자세 상태를 participant attributes 로 공유 (값이 바뀔 때만 전송) */
function RoomFocusPanel({ studyId }: { studyId: number }) {
  const { localParticipant } = useLocalParticipant()
  const publish = useCallback(
    (state: FocusState) => {
      localParticipant
        .setAttributes({
          focus: state.timer,
          posture: state.posture,
          elapsedMin: String(Math.floor(state.elapsed / 60)),
        })
        .catch(() => undefined) // 연결 직후 등 일시적인 실패는 다음 변경 때 다시 전송됨
    },
    [localParticipant],
  )
  return <FocusPanel studyId={studyId} showPreview={false} onStateChange={publish} />
}
