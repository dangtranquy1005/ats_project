# Phân quyền RBAC cho hệ thống ATS

Toàn bộ code được bổ sung trong package `ATS.rbac` — **không sửa code cũ**.

## Áp dụng theo tài liệu hướng dẫn vào đề tài ATS

| Phần trong tài liệu | Áp dụng vào ATS | Không áp dụng / lý do |
|---|---|---|
| **Phần 2–3**: User, Role, Permission (`tainguyen.hanhdong`) | `tbl_roles`, `tbl_permissions`, `tbl_user_roles`, `tbl_role_permissions` với 20 quyền theo nghiệp vụ JD / CV / Scoring / Skills / Users / Audit / RBAC | — |
| **Phần 4.3–4.4**: Kiểm tra Permission động từ DB | `PermissionService` + `PermissionInterceptor` + `@RequirePermission` + `EndpointPermissionRegistry` | **Mục 4.2 (đưa Role vào JWT)**: không sửa `TokenProvider` cũ; frontend gọi `GET /api/v1/rbac/me` để lấy Role + Permission |
| **Phần 5.3**: Row-level Security | Service cũ giữ nguyên kiểm tra chủ JD qua `userId`; thêm `tbl_job_members` + `/api/v1/shared-jobs` | — |
| **Phần 6.1**: Role phân cấp | 3 tầng: `ADMIN` → kế thừa `RECRUITER` → kế thừa `INTERVIEWER` | — |
| **Phần 6.2**: Permission động | Admin tạo Role mới, sửa quyền trực tiếp qua API `/api/v1/rbac/**` | — |
| **Phần 6.3**: Vai trò theo ngữ cảnh (Context-scoped) | Áp dụng theo **từng JD** qua `tbl_job_members` (`VIEWER` / `REVIEWER`): một user có thể là chủ ở JD A, nhưng chỉ là `VIEWER` ở JD B | **Multi-tenant (`TenantId`)**: ATS hiện phục vụ một tổ chức đơn lẻ theo `Job.user`; thêm `TenantId` đòi hỏi sửa toàn bộ entity/repository cũ |
| **Phần 7.1**: Audit Log + Least Privilege | Mọi thao tác gán/thu hồi Role, sửa Role, khoá tài khoản, chia sẻ JD ghi vào `tbl_audit_log`; mở API xem `GET /api/v1/rbac/audit-logs` | — |

## Cây Role phân cấp mặc định

```
INTERVIEWER  (jobs.view, cvs.view, ranking.view, skills.view)
   ▲
RECRUITER    (+ jobs.create/edit/delete/import/share, cvs.upload/review/delete/extract_test, scoring.run, ranking.export)
   ▲
ADMIN        (+ skills.manage, unknown_skills.view, users.manage, audit.view, rbac.manage)
```

- Tự đăng ký (`/api/v1/user/create`) giữ mặc định là `RECRUITER` để tương thích luồng demo hiện có.
- Tài khoản `INTERVIEWER` chỉ xem được các JD được chia sẻ cho mình (không sửa/xoá JD, không tải/xoá CV).

## API mới

### 1. Thông tin quyền của bản thân
- `GET /api/v1/rbac/me` — trả `userStatus`, `assignedRoles`, `effectiveRoles`, `permissions` (chỉ cần đăng nhập).

### 2. Quản trị RBAC, User & Audit Log (`/api/v1/rbac`)
- `GET/POST /api/v1/rbac/permissions` (`rbac.manage`)
- `GET/POST /api/v1/rbac/roles`, `PUT/DELETE /api/v1/rbac/roles/{id}` (`rbac.manage`)
- `POST /api/v1/rbac/users/{userId}/roles`, `DELETE /api/v1/rbac/users/{userId}/roles/{roleName}` (`rbac.manage`)
- `GET /api/v1/rbac/endpoints` (`rbac.manage`)
- `GET /api/v1/rbac/users`, `GET /api/v1/rbac/users/{userId}/roles` (`users.manage`)
- `PATCH /api/v1/rbac/users/{userId}/status` với `{"status": "LOCKED" | "ACTIVE"}` (`users.manage`)
- `GET /api/v1/rbac/audit-logs?action=&entityType=&performedBy=&page=0&size=20` (`audit.view`)

### 3. Chia sẻ JD theo ngữ cảnh & mức bản ghi (`/api/v1/shared-jobs`)
- Chủ JD (`jobs.share`):
  - `GET /api/v1/shared-jobs/manage/{jobId}/members`
  - `POST /api/v1/shared-jobs/manage/{jobId}/members` (`{"email": "...", "accessLevel": "VIEWER" | "REVIEWER"}`)
  - `DELETE /api/v1/shared-jobs/manage/{jobId}/members/{userId}`
- Người được chia sẻ (kiểm tra đồng thời **RBAC Permission** + **Row-level `tbl_job_members`**):
  - `GET /api/v1/shared-jobs`, `GET /api/v1/shared-jobs/{jobId}` (`jobs.view`)
  - `GET /api/v1/shared-jobs/{jobId}/cvs`, `/{cvId}`, `/{cvId}/file`, `/{cvId}/review` (`cvs.view`)
  - `GET /api/v1/shared-jobs/{jobId}/ranking`, `/{jobId}/cvs/{cvId}/match` (`ranking.view`)
  - `PUT /api/v1/shared-jobs/{jobId}/cvs/{cvId}/review` (cần cả quyền `cvs.review` **và** mức `REVIEWER` trên JD đó)

## Lưu ý tương thích với code cũ
- `SkillController` và `UnknownSkillController` cũ vẫn có `@PreAuthorize("hasAuthority('ADMIN')")`. Khi gán Role kế thừa `ADMIN`, `RbacAdminService` tự đồng bộ `tbl_users.role = ADMIN`. Nhưng nếu tạo Role mới có `skills.manage` mà **không** kế thừa `ADMIN`, annotation cũ vẫn chặn cho tới khi được phép bỏ annotation đó ở code cũ.
