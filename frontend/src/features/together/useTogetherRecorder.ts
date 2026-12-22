import { useEffect, useRef, useState } from 'react'
import { toast } from 'sonner'
import { useRecordStudyLog } from '@/api/mutations'
import { createFocusAccumulator } from './togetherTimer'

/**
 * 함께 집중한 시간을 내 학습 기록(이 스터디)으로 남긴다.
 * segment: 지금 집중 라운드의 이름 ("세션id-라운드"), 집중 중이 아니면 null
 * counting: 집중 라운드이고, 자리 비움이 아니고, 방에 연결돼 있을 때 true
 * segmentEndsAt: 이 집중 라운드가 끝나는 시각 (내 시계 기준). 백그라운드 탭은 화면 갱신이 늦어
 *   라운드가 끝난 걸 늦게 알 수 있으므로, 그 뒤의 시간은 세지 않는다
 * 라운드가 바뀌거나(휴식·종료·멈춤) 페이지를 떠날 때 1분 이상 모였으면 저장한다.
 */
export function useTogetherRecorder(studyId: number, segment: string | null, counting: boolean, segmentEndsAt: number | null) {
  const { mutate: record } = useRecordStudyLog()
  const [acc] = useState(createFocusAccumulator)
  const countingRef = useRef(counting)
  const endRef = useRef(segmentEndsAt)

  // 1초마다 (탭이 백그라운드여도 실제 시각 차이로 센다)
  useEffect(() => {
    const id = window.setInterval(() => acc.tick(Math.min(Date.now(), endRef.current ?? Infinity), countingRef.current), 1000)
    return () => window.clearInterval(id)
  }, [acc])

  useEffect(() => {
    countingRef.current = counting
    endRef.current = segmentEndsAt
    acc.tick(Math.min(Date.now(), segmentEndsAt ?? Infinity), counting)
  }, [acc, counting, segmentEndsAt])

  // 라운드가 끝나거나 페이지를 떠나면 저장
  useEffect(() => {
    if (segment === null) return
    return () => {
      acc.tick(Math.min(Date.now(), endRef.current ?? Infinity), countingRef.current)
      const piece = acc.take()
      if (!piece) return
      record(
        {
          studyId,
          startedAt: new Date(piece.startedAt).toISOString(),
          endedAt: new Date(piece.endedAt).toISOString(),
          focusSeconds: piece.focusSeconds,
          postureWarnings: 0,
        },
        {
          onSuccess: (result) =>
            result.queued
              ? toast.info(`함께 집중 ${Math.round(piece.focusSeconds / 60)}분을 이 기기에 보관했어요. 연결되면 올려요.`)
              : toast.success(`함께 집중 ${Math.round(piece.focusSeconds / 60)}분을 학습 기록에 남겼어요.`),
          onError: () => toast.error('집중 시간을 저장하지 못했어요.'),
        },
      )
    }
  }, [segment, studyId, acc, record])
}
