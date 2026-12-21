import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useDeleteStudy, useInviteCode, useJoinStudy, useLeaveStudy } from '@/api/mutations'
import { studyMembersQuery, studyPostsQuery, studyQuery, togetherQuery } from '@/api/queries'
import type { StudyDetail } from '@/api/types'
import { Pagination } from '@/components/Pagination'
import { StudyBoardPanel } from '@/features/board/StudyBoardPanel'
import { ChallengePanel } from '@/features/game/ChallengePanel'
import { ReportButton } from '@/features/report/ReportButton'
import { StudyQuizPanel } from '@/features/studyquiz/StudyQuizPanel'
import { Badge, Button, Card, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { formatDate, formatDateTime } from '@/lib/format'
import { useAuthStore } from '@/stores/auth'

export default function StudyDetailPage() {
  const studyId = Number(useParams().studyId)
  const { data: study, isPending, isError } = useQuery(studyQuery(studyId))

  if (isPending) return <PageLoader />
  if (isError || !study) return <EmptyState title="스터디를 찾을 수 없어요" />

  return (
    <div className="space-y-6">
      <StudyHeader study={study} />
      <StudyTabs study={study} />
    </div>
  )
}

function StudyHeader({ study }: { study: StudyDetail }) {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.status === 'authenticated')
  const join = useJoinStudy()
  const leave = useLeaveStudy(study.id)
  const remove = useDeleteStudy(study.id)

  const onJoin = () => {
    if (!isLoggedIn) {
      navigate('/login', { state: { from: `/studies/${study.id}` } })
      return
    }
    join.mutate(study.id, {
      onSuccess: () => toast.success('스터디에 가입했어요!'),
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  const onLeave = () => {
    if (!window.confirm('스터디에서 탈퇴할까요?')) return
    leave.mutate(undefined, {
      onSuccess: () => {
        toast.success('스터디에서 탈퇴했어요.')
        navigate('/my/studies')
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  const onDelete = () => {
    if (!window.confirm('스터디를 삭제하면 게시글도 모두 삭제됩니다. 삭제할까요?')) return
    remove.mutate(undefined, {
      onSuccess: () => {
        toast.success('스터디를 삭제했어요.')
        navigate('/studies')
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <Card className="p-6 sm:p-8">
      <div className="flex flex-wrap items-center gap-2">
        <Badge>{study.category.label}</Badge>
        {study.myRole === 'LEADER' && <Badge tone="amber">스터디장</Badge>}
        {study.myRole === 'MEMBER' && <Badge tone="green">가입함</Badge>}
        {study.full && !study.myRole && <Badge tone="slate">모집 마감</Badge>}
      </div>
      <h1 className="mt-3 text-2xl font-bold text-slate-900 sm:text-3xl">{study.name}</h1>
      <p className="mt-3 whitespace-pre-line text-slate-600">{study.description}</p>
      <p className="mt-4 text-sm text-slate-400">
        스터디장 {study.leader.nickname} · 멤버 {study.memberCount}/{study.maxMembers}명 · {formatDate(study.createdAt)} 개설
      </p>

      <div className="mt-6 flex flex-wrap gap-2">
        {study.myRole ? (
          <>
            <LinkButton to={`/studies/${study.id}/room`}>🎥 화상 스터디 입장</LinkButton>
            <TogetherButton studyId={study.id} />
          </>
        ) : (
          <Button onClick={onJoin} loading={join.isPending} disabled={study.full}>
            {study.full ? '정원이 가득 찼어요' : '스터디 가입하기'}
          </Button>
        )}
        {isLoggedIn && study.myRole !== 'LEADER' && <ReportButton targetType="STUDY" targetId={study.id} />}
        {study.myRole && <InviteButton studyId={study.id} isLeader={study.myRole === 'LEADER'} />}
        {study.myRole === 'MEMBER' && (
          <Button variant="ghost" onClick={onLeave} loading={leave.isPending}>
            탈퇴
          </Button>
        )}
        {study.myRole === 'LEADER' && (
          <>
            <LinkButton to={`/studies/${study.id}/edit`} variant="secondary">
              수정
            </LinkButton>
            <Button variant="ghost" className="text-rose-600" onClick={onDelete} loading={remove.isPending}>
              삭제
            </Button>
          </>
        )}
      </div>
    </Card>
  )
}

function StudyTabs({ study }: { study: StudyDetail }) {
  type Tab = 'board' | 'quizzes' | 'challenges' | 'posts' | 'members'
  // 알림 링크(?tab=challenges)로 들어오면 그 탭부터
  const [params] = useSearchParams()
  const requested = params.get('tab') as Tab | null
  const memberOnly: Tab[] = ['board', 'quizzes', 'challenges']
  const [tab, setTab] = useState<Tab>(
    requested && (study.myRole || !memberOnly.includes(requested)) ? requested : study.myRole ? 'board' : 'members',
  )
  const tabs = study.myRole
    ? ([
        ['board', '진행 현황'],
        ['quizzes', '함께 푸는 문제집'],
        ['challenges', '챌린지'],
        ['posts', '게시판'],
        ['members', `멤버 ${study.memberCount}`],
      ] as const)
    : ([
        ['posts', '게시판'],
        ['members', `멤버 ${study.memberCount}`],
      ] as const)
  return (
    <div>
      <div className="mb-4 flex gap-1 overflow-x-auto shadow-[inset_0_-1px_0_var(--color-slate-200)]">
        {tabs.map(([key, label]) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={clsx(
              'shrink-0 border-b-2 px-4 py-2.5 text-sm font-semibold whitespace-nowrap transition-colors',
              tab === key ? 'border-brand-600 text-brand-700' : 'border-transparent text-slate-500 hover:text-slate-700',
            )}
          >
            {label}
          </button>
        ))}
      </div>
      {tab === 'board' && <StudyBoardPanel study={study} />}
      {tab === 'quizzes' && <StudyQuizPanel study={study} />}
      {tab === 'challenges' && <ChallengePanel study={study} />}
      {tab === 'posts' && <PostList study={study} />}
      {tab === 'members' && <MemberList studyId={study.id} />}
    </div>
  )
}

function PostList({ study }: { study: StudyDetail }) {
  const [page, setPage] = useState(0)
  const isMember = study.myRole !== null
  const { data, isPending } = useQuery({ ...studyPostsQuery(study.id, page), enabled: isMember })

  if (!isMember) return <EmptyState title="게시판은 스터디 멤버만 볼 수 있어요" />
  if (isPending) return <PageLoader />

  return (
    <div>
      <div className="mb-3 flex justify-end">
        <LinkButton to={`/studies/${study.id}/posts/new`} size="sm">
          글쓰기
        </LinkButton>
      </div>
      {data?.content.length ? (
        <>
          <Card className="divide-y divide-slate-100 p-0">
            {data.content.map((post) => (
              <Link key={post.id} to={`/posts/${post.id}`} className="block px-5 py-4 hover:bg-slate-50">
                <p className="font-medium text-slate-900">{post.title}</p>
                <p className="mt-1 line-clamp-1 text-sm text-slate-500">{post.preview}</p>
                <p className="mt-1.5 text-xs text-slate-400">
                  {post.author.nickname} · {formatDateTime(post.createdAt)}
                </p>
              </Link>
            ))}
          </Card>
          <Pagination page={page} totalPages={data.totalPages} onChange={setPage} />
        </>
      ) : (
        <EmptyState title="아직 글이 없어요" description="첫 글을 남겨보세요!" />
      )}
    </div>
  )
}

function MemberList({ studyId }: { studyId: number }) {
  const { data: members = [], isPending } = useQuery(studyMembersQuery(studyId))
  if (isPending) return <PageLoader />
  return (
    <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
      {members.map((m) => (
        <Card key={m.memberId} className="flex items-center gap-3 p-4">
          <div className="flex size-10 items-center justify-center rounded-full bg-brand-100 font-bold text-brand-700">
            {m.nickname.slice(0, 1)}
          </div>
          <div className="min-w-0 flex-1">
            <p className="truncate font-medium">{m.nickname}</p>
            <p className="text-xs text-slate-400">{formatDate(m.joinedAt)} 가입</p>
          </div>
          {m.role === 'LEADER' && <Badge tone="amber">스터디장</Badge>}
        </Card>
      ))}
    </div>
  )
}

/** 초대 링크 복사 (스터디원 누구나). 스터디장은 링크를 새로 만들어 예전 링크를 무효화할 수 있다 */
function InviteButton({ studyId, isLeader }: { studyId: number; isLeader: boolean }) {
  const invite = useInviteCode(studyId)

  const copy = (regenerate: boolean) => {
    if (regenerate && !window.confirm('새 링크를 만들면 예전 초대 링크는 더 이상 쓸 수 없어요. 계속할까요?')) return
    invite.mutate(regenerate, {
      onSuccess: async ({ code }) => {
        const url = `${window.location.origin}/invite/${code}`
        try {
          await navigator.clipboard.writeText(url)
          toast.success(regenerate ? '새 초대 링크를 복사했어요.' : '초대 링크를 복사했어요. 친구에게 보내보세요!')
        } catch {
          window.prompt('아래 링크를 복사해 보내주세요.', url)
        }
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <>
      <Button variant="secondary" onClick={() => copy(false)} loading={invite.isPending && invite.variables === false}>
        🔗 초대 링크 복사
      </Button>
      {isLeader && (
        <Button variant="ghost" size="sm" onClick={() => copy(true)} loading={invite.isPending && invite.variables === true}>
          링크 새로 만들기
        </Button>
      )}
    </>
  )
}

/** 함께 집중 입장 버튼: 진행 중이면 몇 명이 하고 있는지 같이 보여 준다 */
function TogetherButton({ studyId }: { studyId: number }) {
  const { data } = useQuery(togetherQuery(studyId))
  const running = data?.session && data.session.endsAt > data.serverTime
  return (
    <LinkButton to={`/studies/${studyId}/together`} variant="secondary">
      ⏱ 함께 집중
      {running && (
        <span className="ml-1.5 rounded-full bg-rose-500 px-2 py-0.5 text-xs text-white">
          진행 중 {data.participants.length}명
        </span>
      )}
    </LinkButton>
  )
}
