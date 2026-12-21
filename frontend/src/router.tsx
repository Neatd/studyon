import { lazy } from 'react'
import { createBrowserRouter, isRouteErrorResponse, useRouteError } from 'react-router'
import { Layout } from './components/Layout'
import { RequireAuth } from './components/RequireAuth'
import { EmptyState, LinkButton } from './components/ui'
import HomePage from './pages/HomePage'
import NotFoundPage from './pages/NotFoundPage'
import StudiesPage from './pages/StudiesPage'
import StudyDetailPage from './pages/StudyDetailPage'

// 무거운 화면(화상/자세 인식/폼)은 코드 스플리팅으로 필요할 때만 로드
const LoginPage = lazy(() => import('./pages/LoginPage'))
const SignupPage = lazy(() => import('./pages/SignupPage'))
const OAuthCallbackPage = lazy(() => import('./pages/OAuthCallbackPage'))
const ConsentPage = lazy(() => import('./pages/ConsentPage'))
const OnboardingPage = lazy(() => import('./pages/OnboardingPage'))
const AdminPage = lazy(() => import('./pages/AdminPage'))
const NotebooksPage = lazy(() => import('./pages/NotebooksPage'))
const NotebookPage = lazy(() => import('./pages/NotebookPage'))
const QuizPage = lazy(() => import('./pages/QuizPage'))
const ReviewPage = lazy(() => import('./pages/ReviewPage'))
const PlannerPage = lazy(() => import('./pages/PlannerPage'))
const GamePage = lazy(() => import('./pages/GamePage'))
const ReportPage = lazy(() => import('./pages/ReportPage'))
const InvitePage = lazy(() => import('./pages/InvitePage'))
const ForgotPasswordPage = lazy(() => import('./pages/PasswordResetPages').then((m) => ({ default: m.ForgotPasswordPage })))
const ResetPasswordPage = lazy(() => import('./pages/PasswordResetPages').then((m) => ({ default: m.ResetPasswordPage })))
const TermsPage = lazy(() => import('./pages/legal/LegalPage').then((m) => ({ default: m.TermsPage })))
const PrivacyPage = lazy(() => import('./pages/legal/LegalPage').then((m) => ({ default: m.PrivacyPage })))
const StudyFormPage = lazy(() => import('./pages/StudyFormPage'))
const PostFormPage = lazy(() => import('./pages/PostFormPage'))
const PostDetailPage = lazy(() => import('./pages/PostDetailPage'))
const MyStudiesPage = lazy(() => import('./pages/MyStudiesPage'))
const MyPage = lazy(() => import('./pages/MyPage'))
const RankingPage = lazy(() => import('./pages/RankingPage'))
const FocusRoomPage = lazy(() => import('./pages/FocusRoomPage'))
const StudyRoomPage = lazy(() => import('./pages/StudyRoomPage'))
const TogetherPage = lazy(() => import('./pages/TogetherPage'))
const ExamPrepPage = lazy(() => import('./pages/ExamPrepPage'))

function RouteError() {
  const error = useRouteError()
  const message = isRouteErrorResponse(error) ? `${error.status} ${error.statusText}` : '예상치 못한 오류가 발생했어요.'
  return (
    <div className="mx-auto max-w-xl py-24">
      <EmptyState title={message} action={<LinkButton to="/">홈으로</LinkButton>} />
    </div>
  )
}

export const router = createBrowserRouter([
  {
    element: <Layout />,
    errorElement: <RouteError />,
    children: [
      // 누구나
      { path: '/', element: <HomePage /> },
      { path: '/login', element: <LoginPage /> },
      { path: '/signup', element: <SignupPage /> },
      { path: '/oauth/callback', element: <OAuthCallbackPage /> },
      { path: '/studies', element: <StudiesPage /> },
      { path: '/studies/:studyId', element: <StudyDetailPage /> },
      { path: '/ranking', element: <RankingPage /> },
      { path: '/terms', element: <TermsPage /> },
      { path: '/invite/:code', element: <InvitePage /> },
      { path: '/forgot-password', element: <ForgotPasswordPage /> },
      { path: '/reset-password', element: <ResetPasswordPage /> },
      { path: '/privacy', element: <PrivacyPage /> },

      // 로그인 필요
      {
        element: <RequireAuth />,
        children: [
          { path: '/studies/new', element: <StudyFormPage /> },
          { path: '/studies/:studyId/edit', element: <StudyFormPage /> },
          { path: '/studies/:studyId/room', element: <StudyRoomPage /> },
          { path: '/studies/:studyId/together', element: <TogetherPage /> },
          { path: '/exams/:examId', element: <ExamPrepPage /> },
          { path: '/studies/:studyId/posts/new', element: <PostFormPage /> },
          { path: '/posts/:postId', element: <PostDetailPage /> },
          { path: '/posts/:postId/edit', element: <PostFormPage /> },
          { path: '/my/studies', element: <MyStudiesPage /> },
          { path: '/my/profile', element: <MyPage /> },
          { path: '/focus', element: <FocusRoomPage /> },
          { path: '/consent', element: <ConsentPage /> },
          { path: '/onboarding', element: <OnboardingPage /> },
          { path: '/admin', element: <AdminPage /> },
          { path: '/notebooks', element: <NotebooksPage /> },
          { path: '/notebooks/:id', element: <NotebookPage /> },
          { path: '/quizzes/:id', element: <QuizPage /> },
          { path: '/review', element: <ReviewPage /> },
          { path: '/planner', element: <PlannerPage /> },
          { path: '/game', element: <GamePage /> },
          { path: '/report', element: <ReportPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
])
