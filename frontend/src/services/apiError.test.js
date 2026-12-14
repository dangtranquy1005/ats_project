import test from 'node:test';
import assert from 'node:assert/strict';
import { apiError } from './apiError.js';

test('apiError handles network failures, server messages, and HTTP status fallbacks', () => {
  assert.equal(apiError({}), 'Không kết nối được hệ thống. Vui lòng thử lại sau.');
  assert.equal(apiError({ response: { status: 403, data: {} } }), 'Bạn không có quyền thực hiện thao tác này.');
  assert.equal(apiError({ response: { status: 409, data: { message: 'Email đã tồn tại' } } }), 'Email đã tồn tại');
  assert.equal(apiError({ response: { status: 400, data: { error: { message: 'Dữ liệu sai' } } } }), 'Dữ liệu sai');
  assert.equal(apiError({ response: { status: 502, data: {} } }), 'Yêu cầu thất bại (HTTP 502).');
});
