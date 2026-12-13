import type { PostureIssue } from './postureRules'

/**
 * 자세 문제별 교정 팁과 쉬는 시간에 할 스트레칭.
 * 의학적 진단·치료가 아닌 생활 습관 수준의 안내다 (통증이 있으면 전문가 상담).
 */
export const ISSUE_GUIDES: Record<PostureIssue, { tip: string; stretch: { name: string; how: string } }> = {
  SHOULDER_TILT: {
    tip: '한쪽 팔로 턱을 괴거나 다리를 꼬지 않았는지 확인해요.',
    stretch: { name: '어깨 으쓱 내리기', how: '양어깨를 귀 쪽으로 5초 올렸다가 힘을 빼며 툭 떨어뜨리기, 5번' },
  },
  HEAD_TILT: {
    tip: '모니터가 몸 정면에 오도록 위치를 맞춰요.',
    stretch: { name: '목 옆 늘리기', how: '오른손으로 머리를 오른쪽으로 살짝 당겨 15초, 반대쪽도' },
  },
  HEAD_SIDE: {
    tip: '모니터와 키보드를 몸 정면 가운데에 두세요.',
    stretch: { name: '목 돌리기', how: '천천히 좌우로 고개를 돌려 어깨 너머 보기, 각 5초씩 3번' },
  },
  HEAD_DOWN: {
    tip: '모니터 윗부분이 눈높이에 오게 올리고, 책은 독서대에 세워요.',
    stretch: { name: '턱 당기기 (친 턱)', how: '시선은 정면, 턱을 뒤로 밀어 이중턱 만들기 5초, 10번' },
  },
  FORWARD_HEAD: {
    tip: '귀가 어깨 바로 위에 오도록 앉고, 화면 쪽으로 몸을 내밀지 않아요. 글씨가 작으면 화면을 확대해요.',
    stretch: { name: '벽 턱 당기기', how: '벽에 등과 뒤통수를 대고 턱을 당겨 뒤통수로 벽 밀기 5초, 10번' },
  },
  TOO_CLOSE: {
    tip: '화면과 50~70cm(팔을 뻗으면 손끝이 닿을 정도) 거리를 두세요.',
    stretch: { name: '20-20-20 눈 쉬기', how: '20분마다 6m 이상 먼 곳을 20초 바라보기' },
  },
  SLOUCH: {
    tip: '엉덩이를 의자 깊숙이 넣고 등받이에 기대요. 발바닥은 바닥에 붙여요.',
    stretch: { name: '가슴 펴기', how: '양손을 등 뒤로 깍지 끼고 가슴을 활짝 펴며 15초, 3번' },
  },
}
