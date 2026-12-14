import test from 'node:test';
import assert from 'node:assert/strict';
import { CV_STATES, cvStage, isProcessing, validateFiles } from './cvPresentation.js';

test('isProcessing and cvStage distinguish PDF extraction, NLP parsing, and failure states', () => {
  assert.equal(isProcessing('PENDING'), true);
  assert.equal(isProcessing('PARSING'), true);
  assert.equal(isProcessing('PARSED'), false);
  assert.equal(cvStage({ status: 'PENDING', textExtracted: false }), 'Chờ đọc PDF');
  assert.equal(cvStage({ status: 'PENDING', textExtracted: true }), 'Chờ NLP phân tích');
  assert.equal(cvStage({ status: 'PARSING', textExtracted: false }), 'Đang đọc PDF');
  assert.equal(cvStage({ status: 'PARSING', textExtracted: true }), 'NLP đang phân tích');
  assert.equal(cvStage({ status: 'PARSED_FAILED', errorMessage: 'PDF hỏng' }), 'PDF hỏng');
  assert.equal(cvStage({ status: 'SCORED' }), CV_STATES.SCORED);
});

test('validateFiles rejects non-pdf, empty, overly long filenames, and >10MB files', () => {
  const valid = { name: 'cv.pdf', size: 1024 };
  const wrongExt = { name: 'cv.docx', size: 1024 };
  const empty = { name: 'empty.pdf', size: 0 };
  const longName = { name: `${'a'.repeat(252)}.pdf`, size: 1024 };
  const tooBig = { name: 'big.pdf', size: 10 * 1024 * 1024 + 1 };

  const results = validateFiles([valid, wrongExt, empty, longName, tooBig]);
  assert.equal(results[0].error, null);
  assert.equal(results[1].error, 'Chỉ hỗ trợ file PDF.');
  assert.equal(results[2].error, 'File rỗng.');
  assert.equal(results[3].error, 'Tên file vượt quá 255 ký tự.');
  assert.equal(results[4].error, 'File vượt quá 10 MB.');
});
