// 前端只做选择提示；最终格式、文件头和大小由后端再次校验。
export const MAX_CASE_FILES = 9
export const MAX_CASE_FILE_SIZE = 10 * 1024 * 1024
export function isPdfAttachment(file) {
  // OBS 签名 URL 带查询参数，类型判断使用元数据或文件名。
  return file.fileType === 'pdf' || file.type === 'application/pdf' || /\.pdf$/i.test(file.fileName || file.originalName || file.name || '')
}
export function canUploadCaseFile(file) {
  if (['image/jpeg', 'image/png', 'image/gif', 'image/webp', 'application/pdf'].includes(file.type)) return true
  return (!file.type || file.type === 'application/octet-stream') && /\.pdf$/i.test(file.name || '')
}

/** 首次报案与补件共用格式校验、去重及预览地址生成。调用方在移除附件时释放地址。 */
export function appendCaseFiles(images, files) {
  const selected = Array.from(files || [])
  const remaining = MAX_CASE_FILES - images.length
  const issues = []
  for (const file of selected) {
    if (images.some(item => item.file.name === file.name && item.file.size === file.size && item.file.lastModified === file.lastModified)) continue
    if (images.length >= MAX_CASE_FILES) {
      issues.push(`本次最多还能添加 ${remaining} 个文件`)
      break
    }
    if (!canUploadCaseFile(file)) issues.push(`${file.name} 格式不支持，请选择 PDF、JPG、PNG、GIF 或 WebP`)
    else if (!file.size || file.size > MAX_CASE_FILE_SIZE) issues.push(`${file.name} 为空或超过 10MB`)
    else {
      images.push({ id: `${Date.now()}-${Math.random()}`, file, isPdf: isPdfAttachment(file), url: URL.createObjectURL(file) })
    }
  }
  return issues.join('；')
}
