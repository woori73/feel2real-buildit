export const PAPER_FORMATS = 'HTML·PDF·HWP·HWPX·DOC·DOCX'
export const PAPER_ACCEPT = '.html,.htm,.pdf,.hwp,.hwpx,.doc,.docx,text/html,application/pdf,application/x-hwp,application/hwp+zip,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document'
const BINARY_MIME: Record<string, string> = {
  pdf: 'application/pdf', hwp: 'application/x-hwp', hwpx: 'application/hwp+zip',
  doc: 'application/msword', docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
}
export const VERIFICATION_ACCEPT = '.md,.markdown,.txt,text/markdown,text/plain'
export const MAX_ARTIFACT_BYTES = 30 * 1024 * 1024

export function readExamArtifact(file: File, verification = false): Promise<string> {
  const supported = verification ? /\.(md|markdown|txt)$/i : /\.(html?|pdf|hwpx?|docx?)$/i
  if (!supported.test(file.name)) return Promise.reject(new Error(verification ? '제작·검수는 MD·TXT 파일을 선택해 주세요.' : `문제지·해설지는 ${PAPER_FORMATS} 파일을 선택해 주세요.`))
  if (!file.size || file.size > MAX_ARTIFACT_BYTES) return Promise.reject(new Error('파일당 30MB 이하의 비어 있지 않은 파일을 선택해 주세요.'))
  const mime = !verification ? BINARY_MIME[file.name.split('.').pop()!.toLowerCase()] : undefined
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      const content = String(reader.result || '')
      // 기기의 MIME 누락/오인식과 무관하게 원본 바이트를 보존한다.
      resolve(mime ? `data:${mime};base64,` + content.slice(content.indexOf(',') + 1) : content)
    }
    reader.onerror = () => reject(new Error(`${file.name} 파일을 읽지 못했습니다. 파일을 다시 선택해 주세요.`))
    if (mime) reader.readAsDataURL(file)
    else reader.readAsText(file)
  })
}
