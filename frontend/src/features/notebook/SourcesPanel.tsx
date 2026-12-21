import { useRef, useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useAddText, useDeleteSource, useUploadImages, useUploadPdf } from '@/api/mutations'
import type { NotebookDetail } from '@/api/types'
import { Button, Card, Input, Textarea } from '@/components/ui'
import { MAX_PHOTOS, shrinkPhoto } from './resizeImage'

/** 자료 패널: PDF 끌어다 놓기·선택, 필기·교재 사진, 텍스트 붙여 넣기, 자료 목록 */
export function SourcesPanel({ notebook }: { notebook: NotebookDetail }) {
  const upload = useUploadPdf(notebook.id)
  const uploadPhotos = useUploadImages(notebook.id)
  const photoRef = useRef<HTMLInputElement>(null)
  const [shrinking, setShrinking] = useState(false)
  const addText = useAddText(notebook.id)
  const remove = useDeleteSource(notebook.id)
  const fileRef = useRef<HTMLInputElement>(null)
  const [dragging, setDragging] = useState(false)
  const [pasting, setPasting] = useState(false)
  const [textTitle, setTextTitle] = useState('')
  const [text, setText] = useState('')

  const onPhotos = async (files: File[]) => {
    if (files.length === 0) return
    if (files.length > MAX_PHOTOS) {
      toast.error(`사진은 한 번에 ${MAX_PHOTOS}장까지 올릴 수 있어요.`)
      return
    }
    setShrinking(true)
    let photos: Blob[]
    try {
      photos = await Promise.all(files.map(shrinkPhoto))
    } catch {
      toast.error('이 사진은 열 수 없어요. JPG·PNG 로 다시 시도해 주세요.')
      return
    } finally {
      setShrinking(false)
    }
    uploadPhotos.mutate(photos, {
      onSuccess: (s) => toast.success(`사진 ${s.pageCount}장에서 ${s.charCount.toLocaleString()}자를 읽었어요.`),
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  const onFiles = (files: FileList | null) => {
    const list = files ? Array.from(files) : []
    // 끌어다 놓은 게 사진이면 사진으로 처리
    if (list.length > 0 && list.every((f) => f.type.startsWith('image/'))) {
      void onPhotos(list)
      return
    }
    const file = list[0]
    if (!file) return
    if (!file.name.toLowerCase().endsWith('.pdf')) {
      toast.error('PDF 파일만 올릴 수 있어요.')
      return
    }
    if (file.size > 15 * 1024 * 1024) {
      toast.error('15MB 이하의 PDF 를 올려주세요.')
      return
    }
    upload.mutate(file, {
      onSuccess: (s) => toast.success(`'${s.title}' ${s.pageCount}쪽을 읽었어요${s.extraction === 'OCR' ? ' (스캔본을 AI 로 읽음)' : ''}.`),
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  const onPaste = () =>
    addText.mutate(
      { title: textTitle.trim() || '붙여 넣은 텍스트', text },
      {
        onSuccess: () => {
          setPasting(false)
          setText('')
          setTextTitle('')
          toast.success('자료를 추가했어요.')
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )

  return (
    <Card className="flex flex-col gap-3 p-4">
      <div className="flex items-center justify-between">
        <p className="text-sm font-bold">자료 {notebook.sources.length}</p>
        <AiBadge notebook={notebook} />
      </div>

      <div
        onDragOver={(e) => {
          e.preventDefault()
          setDragging(true)
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault()
          setDragging(false)
          onFiles(e.dataTransfer.files)
        }}
        className={`rounded-xl border-2 border-dashed p-4 text-center text-xs transition ${
          dragging ? 'border-brand-500 bg-brand-50' : 'border-slate-200 text-slate-500'
        }`}
      >
        {upload.isPending ? (
          <p className="py-2 font-semibold text-brand-600">PDF 를 읽는 중… (큰 파일은 1분까지 걸려요)</p>
        ) : shrinking || uploadPhotos.isPending ? (
          <p className="py-2 font-semibold text-brand-600">사진 속 글자를 읽는 중… (30초 안팎)</p>
        ) : (
          <>
            <p>PDF·사진을 여기에 끌어다 놓거나</p>
            <div className="mt-2 flex flex-col gap-1.5">
              <Button size="sm" variant="secondary" onClick={() => fileRef.current?.click()}>
                PDF 선택
              </Button>
              <Button size="sm" variant="secondary" onClick={() => photoRef.current?.click()}>
                📷 필기·교재 사진
              </Button>
              <Button size="sm" variant="ghost" onClick={() => setPasting((v) => !v)}>
                텍스트 붙여 넣기
              </Button>
            </div>
            <p className="mt-2 text-[11px] text-slate-400">PDF 15MB · 300쪽, 사진 {MAX_PHOTOS}장까지 · 원본 파일은 저장하지 않아요</p>
          </>
        )}
        <input
          ref={fileRef}
          type="file"
          accept="application/pdf,.pdf"
          className="hidden"
          aria-label="PDF 파일"
          onChange={(e) => {
            onFiles(e.target.files)
            e.target.value = ''
          }}
        />
        {/* 휴대폰에서는 카메라로 바로 찍거나 앨범에서 여러 장을 고를 수 있다 */}
        <input
          ref={photoRef}
          type="file"
          accept="image/*"
          multiple
          className="hidden"
          aria-label="사진 파일"
          onChange={(e) => {
            void onPhotos(e.target.files ? Array.from(e.target.files) : [])
            e.target.value = ''
          }}
        />
      </div>

      {pasting && (
        <div className="space-y-2">
          <Input placeholder="자료 이름" value={textTitle} onChange={(e) => setTextTitle(e.target.value)} aria-label="자료 이름" />
          <Textarea
            rows={6}
            placeholder="강의 노트, 교재 내용, 웹 문서를 붙여 넣으세요"
            value={text}
            onChange={(e) => setText(e.target.value)}
            aria-label="자료 내용"
          />
          <Button size="sm" className="w-full" onClick={onPaste} loading={addText.isPending} disabled={text.trim().length < 20}>
            자료 추가
          </Button>
        </div>
      )}

      <ul className="space-y-1.5">
        {notebook.sources.map((s) => (
          <li key={s.id} className="group flex items-center gap-2 rounded-lg px-2 py-1.5 text-sm hover:bg-slate-50">
            <span>{s.type === 'PDF' ? '📄' : s.type === 'IMAGE' ? '📷' : '📝'}</span>
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{s.title}</span>
              <span className="text-[11px] text-slate-400">
                {s.pageCount > 0 ? `${s.pageCount}${s.type === 'IMAGE' ? '장' : '쪽'} · ` : ''}
                {s.charCount.toLocaleString()}자{s.extraction === 'OCR' ? ' · AI 판독' : ''}
              </span>
            </span>
            <button
              type="button"
              aria-label={`${s.title} 삭제`}
              className="text-xs text-slate-300 opacity-0 group-hover:opacity-100 hover:text-rose-600 focus:opacity-100"
              onClick={() => window.confirm(`'${s.title}' 자료를 지울까요?`) && remove.mutate(s.id)}
            >
              삭제
            </button>
          </li>
        ))}
      </ul>
    </Card>
  )
}

function AiBadge({ notebook }: { notebook: NotebookDetail }) {
  const { ai } = notebook
  if (ai.dailyLimit > 0 && ai.available) {
    return <span className="text-[11px] text-violet-600">✨ 오늘 AI {ai.remainingToday}회 남음</span>
  }
  return (
    <span className="text-[11px] text-slate-400" title="AI 를 쓸 수 없을 때는 자료 문장으로 답하고 문제를 만들어요">
      기본 모드
    </span>
  )
}
