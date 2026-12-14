export const ROLES = ['ADMIN', 'RECRUITER', 'HIRING_MANAGER'];

export const ROLE_LABELS = {
  ADMIN: 'Quản trị viên',
  RECRUITER: 'Nhà tuyển dụng',
  HIRING_MANAGER: 'Quản lý tuyển dụng',
};

export const ROLE_PERMISSIONS = {
  RECRUITER: [
    'SKILL_READ',
    'JOB_READ',
    'JOB_WRITE',
    'CV_READ',
    'CV_UPLOAD',
    'CV_DELETE',
    'CV_REVIEW',
    'SCORING_RUN',
    'SCORING_EXPORT',
  ],
  HIRING_MANAGER: [
    'SKILL_READ',
    'JOB_READ',
    'CV_READ',
    'CV_REVIEW',
    'SCORING_EXPORT',
  ],
  ADMIN: [
    'USER_READ',
    'USER_MANAGE',
    'SKILL_READ',
    'SKILL_MANAGE',
    'JOB_READ',
    'JOB_WRITE',
    'CV_READ',
    'CV_UPLOAD',
    'CV_DELETE',
    'CV_REVIEW',
    'SCORING_RUN',
    'SCORING_EXPORT',
  ],
};

export function getUserPermissions(user) {
  if (Array.isArray(user?.permissions) && user.permissions.length > 0) {
    return user.permissions;
  }
  return ROLE_PERMISSIONS[user?.role] || [];
}

export function hasPermission(user, permission) {
  if (!permission) return true;
  return getUserPermissions(user).includes(permission);
}

const SCREEN_PERMISSIONS = {
  'screen-jd': 'JOB_READ',
  'screen-upload': 'CV_READ',
  'screen-ranking': 'JOB_READ',
  'screen-report': 'CV_READ',
  'screen-skills': 'SKILL_READ',
  'screen-users': 'USER_MANAGE',
};

export function canAccessScreen(user, screenId) {
  return hasPermission(user, SCREEN_PERMISSIONS[screenId]);
}
