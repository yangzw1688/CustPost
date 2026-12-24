import test from 'node:test'
import assert from 'node:assert/strict'
import { appendCaseFiles, canUploadCaseFile, isPdfAttachment, MAX_CASE_FILES, MAX_CASE_FILE_SIZE } from '../../../../shared/frontend/files/case-files.mjs'
test('case files support PDF and existing images', () => {
  for (const type of ['application/pdf', 'image/jpeg', 'image/png', 'image/gif', 'image/webp']) assert(canUploadCaseFile({ type, name: 'report' }))
  assert(canUploadCaseFile({ type: '', name: 'REPORT.PDF' }))
  assert(canUploadCaseFile({ type: 'application/octet-stream', name: 'report.pdf' }))
  assert(!canUploadCaseFile({ type: 'image/svg+xml', name: 'report.svg' }))
  assert(!canUploadCaseFile({ type: 'text/html', name: 'report.pdf' }))
  assert.equal(MAX_CASE_FILES, 9)
  assert.equal(MAX_CASE_FILE_SIZE, 10 * 1024 * 1024)
})
test('detail distinguishes PDFs independently from signed URLs', () => {
  assert(isPdfAttachment({ fileType: 'pdf', fileUrl: 'https://example.com/signed?token=1' }))
  assert(isPdfAttachment({ fileName: 'report.PDF' }))
  assert(!isPdfAttachment({ fileName: 'report.jpg', fileUrl: 'https://example.com/a.pdf?token=1' }))
})

test('submission and supplement skip duplicates and invalid files without losing the last available slot', () => {
  const pdf = name => Object.assign(new Blob(['%PDF-1.4'], { type: 'application/pdf' }), { name, lastModified: 1 })
  const images = []
  try {
    const originals = Array.from({ length: MAX_CASE_FILES - 1 }, (_, i) => pdf(i + '.pdf'))
    assert.equal(appendCaseFiles(images, originals), '')
    const last = pdf('receipt.pdf')
    const error = appendCaseFiles(images, [originals[0], { name: 'bad.txt', type: 'text/plain' }, last])
    assert.match(error, /bad\.txt/)
    assert.equal(images.length, MAX_CASE_FILES)
    assert.equal(images.at(-1).file, last)
    assert.equal(images.at(-1).isPdf, true)
    assert.ok(appendCaseFiles(images, [pdf('extra.pdf')]))
    assert.equal(images.length, MAX_CASE_FILES)
  } finally {
    images.forEach(image => URL.revokeObjectURL(image.url))
  }
})
