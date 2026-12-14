import test from 'node:test';
import assert from 'node:assert/strict';
import { canAccessScreen, getUserPermissions, hasPermission } from './permissions.js';

test('ADMIN has all management permissions including USER_MANAGE and SKILL_MANAGE', () => {
  const admin = { role: 'ADMIN' };
  assert.equal(hasPermission(admin, 'USER_MANAGE'), true);
  assert.equal(hasPermission(admin, 'SKILL_MANAGE'), true);
  assert.equal(canAccessScreen(admin, 'screen-users'), true);
});

test('RECRUITER can run recruitment workflow but cannot manage users or skill dictionary', () => {
  const recruiter = { role: 'RECRUITER' };
  assert.equal(hasPermission(recruiter, 'JOB_WRITE'), true);
  assert.equal(hasPermission(recruiter, 'CV_UPLOAD'), true);
  assert.equal(hasPermission(recruiter, 'SCORING_RUN'), true);
  assert.equal(hasPermission(recruiter, 'USER_MANAGE'), false);
  assert.equal(hasPermission(recruiter, 'SKILL_MANAGE'), false);
  assert.equal(canAccessScreen(recruiter, 'screen-users'), false);
});

test('HIRING_MANAGER can read, review, and export but cannot write JDs or upload/delete CVs', () => {
  const hm = { role: 'HIRING_MANAGER' };
  assert.equal(hasPermission(hm, 'JOB_READ'), true);
  assert.equal(hasPermission(hm, 'CV_READ'), true);
  assert.equal(hasPermission(hm, 'CV_REVIEW'), true);
  assert.equal(hasPermission(hm, 'SCORING_EXPORT'), true);
  assert.equal(hasPermission(hm, 'JOB_WRITE'), false);
  assert.equal(hasPermission(hm, 'CV_UPLOAD'), false);
  assert.equal(hasPermission(hm, 'CV_DELETE'), false);
  assert.equal(hasPermission(hm, 'SCORING_RUN'), false);
});

test('explicit permissions array from backend overrides fallback map', () => {
  const custom = { role: 'RECRUITER', permissions: ['JOB_READ'] };
  assert.deepEqual(getUserPermissions(custom), ['JOB_READ']);
  assert.equal(hasPermission(custom, 'JOB_READ'), true);
  assert.equal(hasPermission(custom, 'JOB_WRITE'), false);
});
