import test from 'node:test';
import assert from 'node:assert/strict';
import { isCustomSkillImportance, skillImportanceLabel } from './skillImportance.js';

test('skillImportanceLabel maps standard weights and handles legacy/invalid values', () => {
  assert.equal(skillImportanceLabel(1), 'Bình thường');
  assert.equal(skillImportanceLabel('2'), 'Quan trọng');
  assert.equal(skillImportanceLabel(3), 'Rất quan trọng');
  assert.equal(skillImportanceLabel(2.5), 'Thiết lập trước đây');
  assert.equal(skillImportanceLabel(0), 'Chưa chọn');
  assert.equal(skillImportanceLabel(null), 'Chưa chọn');
});

test('isCustomSkillImportance detects positive non-standard weights', () => {
  assert.equal(isCustomSkillImportance(1), false);
  assert.equal(isCustomSkillImportance(2), false);
  assert.equal(isCustomSkillImportance(3), false);
  assert.equal(isCustomSkillImportance(1.5), true);
  assert.equal(isCustomSkillImportance(-1), false);
  assert.equal(isCustomSkillImportance(NaN), false);
});
