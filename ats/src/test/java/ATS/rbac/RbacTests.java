package ATS.rbac;

import ATS.controller.ApiExceptionHandler;
import ATS.dto.CvReviewRequest;
import ATS.dto.CvReviewResponse;
import ATS.dto.JobDetailResponse;
import ATS.entities.AuditLog;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.entities.User;
import ATS.enums.HrReviewStatus;
import ATS.enums.JobStatus;
import ATS.enums.UserStatus;
import ATS.rbac.dto.RbacDtos.*;
import ATS.rbac.entity.*;
import ATS.rbac.repository.*;
import ATS.repository.*;
import ATS.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerMapping;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Kiểm thử RBAC (mục 7.1):
 * - Phân cấp Role 3 tầng (ADMIN -> RECRUITER -> INTERVIEWER)
 * - Kiểm tra Permission động từ DB qua PermissionInterceptor + @RequirePermission + EndpointPermissionRegistry
 * - Quản trị Role, khoá/mở khoá User, ghi & lọc Audit Log
 * - Row-level & Context-scoped Security cho Shared Job (VIEWER vs REVIEWER, chống truy cập chéo JD)
 */
class RbacTests {

    private UserRepository users;
    private RoleRepository roles;
    private PermissionRepository permissions;
    private UserRoleRepository userRoles;
    private AuditLogRepository auditLogs;
    private JobMemberRepository jobMembers;
    private JobRepository jobs;
    private CVRepository cvs;

    private PermissionService permissionService;
    private PermissionInterceptor interceptor;
    private RbacAdminService adminService;
    private SharedJobService sharedJobService;

    private CvReviewService cvReviewService;
    private JobService jobService;

    private Role interviewer;
    private Role recruiter;
    private Role admin;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        roles = mock(RoleRepository.class);
        permissions = mock(PermissionRepository.class);
        userRoles = mock(UserRoleRepository.class);
        auditLogs = mock(AuditLogRepository.class);
        jobMembers = mock(JobMemberRepository.class);
        jobs = mock(JobRepository.class);
        cvs = mock(CVRepository.class);

        permissionService = new PermissionService(users, userRoles, roles);
        interceptor = new PermissionInterceptor(permissionService, new EndpointPermissionRegistry());
        adminService = new RbacAdminService(roles, permissions, userRoles, users, auditLogs, permissionService);

        jobService = mock(JobService.class);
        cvReviewService = mock(CvReviewService.class);
        sharedJobService = new SharedJobService(
                jobMembers, jobs, cvs, users, jobService,
                mock(CvQueryService.class), mock(ScoringService.class),
                cvReviewService, adminService);

        interviewer = role(1L, "INTERVIEWER", null,
                "jobs.view", "cvs.view", "ranking.view", "skills.view");
        recruiter = role(2L, "RECRUITER", interviewer,
                "jobs.create", "jobs.edit", "jobs.delete", "jobs.share",
                "cvs.upload", "cvs.review", "cvs.delete", "scoring.run", "ranking.export");
        admin = role(3L, "ADMIN", recruiter,
                "skills.manage", "unknown_skills.view", "users.manage", "audit.view", "rbac.manage");

        when(roles.findByName("INTERVIEWER")).thenReturn(Optional.of(interviewer));
        when(roles.findByName("RECRUITER")).thenReturn(Optional.of(recruiter));
        when(roles.findByName("ADMIN")).thenReturn(Optional.of(admin));
        when(auditLogs.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    // ===================== 1. Phân cấp Role 3 tầng =====================

    @Test
    void threeLevelHierarchyInheritsCorrectly() {
        assign("viewer@ats.vn", interviewer);
        assign("hr@ats.vn", recruiter);
        assign("admin@ats.vn", admin);

        // INTERVIEWER chỉ có quyền xem
        assertEquals(Set.of("jobs.view", "cvs.view", "ranking.view", "skills.view"),
                permissionService.getEffectivePermissions("viewer@ats.vn"));
        assertFalse(permissionService.userHasPermission("viewer@ats.vn", "jobs.create"));
        assertFalse(permissionService.userHasPermission("viewer@ats.vn", "cvs.review"));

        // RECRUITER kế thừa INTERVIEWER + quyền tuyển dụng, không có quyền ADMIN
        assertTrue(permissionService.userHasPermission("hr@ats.vn", "jobs.view"));
        assertTrue(permissionService.userHasPermission("hr@ats.vn", "jobs.share"));
        assertTrue(permissionService.userHasPermission("hr@ats.vn", "cvs.review"));
        assertFalse(permissionService.userHasPermission("hr@ats.vn", "users.manage"));
        assertFalse(permissionService.userHasPermission("hr@ats.vn", "audit.view"));
        assertFalse(permissionService.userHasPermission("hr@ats.vn", "rbac.manage"));
        assertEquals(Set.of("RECRUITER", "INTERVIEWER"), permissionService.getEffectiveRoleNames("hr@ats.vn"));

        // ADMIN kế thừa cả RECRUITER và INTERVIEWER
        assertTrue(permissionService.userHasPermission("admin@ats.vn", "jobs.view"));
        assertTrue(permissionService.userHasPermission("admin@ats.vn", "jobs.create"));
        assertTrue(permissionService.userHasPermission("admin@ats.vn", "users.manage"));
        assertTrue(permissionService.userHasPermission("admin@ats.vn", "audit.view"));
        assertTrue(permissionService.userHasPermission("admin@ats.vn", "rbac.manage"));
        assertEquals(Set.of("ADMIN", "RECRUITER", "INTERVIEWER"),
                permissionService.getEffectiveRoleNames("admin@ats.vn"));
    }

    @Test
    void userWithoutAssignmentFallsBackToLegacyEnumRole() {
        when(userRoles.findByUserEmail("new@ats.vn")).thenReturn(List.of());
        User user = user(10L, "new@ats.vn", null);
        when(users.findByEmail("new@ats.vn")).thenReturn(Optional.of(user));
        assertTrue(permissionService.userHasPermission("new@ats.vn", "jobs.view"));
        assertTrue(permissionService.userHasPermission("new@ats.vn", "jobs.create"));
        assertFalse(permissionService.userHasPermission("new@ats.vn", "rbac.manage"));
    }

    @Test
    void hierarchyCycleDoesNotLoopForever() {
        interviewer.setParent(admin);
        assertEquals(3, PermissionService.expandHierarchy(List.of(admin)).size());
    }

    // ===================== 2. PermissionInterceptor & MockMvc HTTP =====================

    @Test
    void interceptorEnforcesPermissionsOnLegacyAndAnnotatedRoutes() throws Exception {
        assign("viewer@ats.vn", interviewer);
        login("viewer@ats.vn");
        assertTrue(interceptor.preHandle(request("GET", "/api/v1/jobs"), new MockHttpServletResponse(),
                handler(Legacy.class, "any")));
        var deniedCreate = assertThrows(ResponseStatusException.class, () -> interceptor.preHandle(
                request("POST", "/api/v1/jobs"), new MockHttpServletResponse(), handler(Legacy.class, "any")));
        assertEquals(HttpStatus.FORBIDDEN, deniedCreate.getStatusCode());

        assign("hr@ats.vn", recruiter);
        login("hr@ats.vn");
        assertTrue(interceptor.preHandle(request("POST", "/api/v1/jobs"), new MockHttpServletResponse(),
                handler(Legacy.class, "any")));
        var deniedSkill = assertThrows(ResponseStatusException.class, () -> interceptor.preHandle(
                request("DELETE", "/api/v1/skills/{id}"), new MockHttpServletResponse(), handler(Legacy.class, "any")));
        assertEquals(HttpStatus.FORBIDDEN, deniedSkill.getStatusCode());
    }

    @Test
    void mockMvcEnforcesMethodLevelPermissionsOnRbacController() throws Exception {
        Role userMgrRole = role(4L, "USER_MGR", null, "users.manage");
        assign("um@ats.vn", userMgrRole);
        User target = user(20L, "hr@ats.vn", ATS.enums.Role.RECRUITER);
        when(users.findAll()).thenReturn(List.of(target));
        when(users.findById(20L)).thenReturn(Optional.of(target));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRoles.findByUserEmail("hr@ats.vn")).thenReturn(List.of());
        when(users.findByEmail("hr@ats.vn")).thenReturn(Optional.of(target));

        MockMvc mvc = MockMvcBuilders
                .standaloneSetup(new RbacController(adminService, new EndpointPermissionRegistry()),
                        new RbacMeController(adminService))
                .setControllerAdvice(new ApiExceptionHandler())
                .addInterceptors(interceptor)
                .build();

        var principal = new UsernamePasswordAuthenticationToken("um@ats.vn", null, List.of());
        login("um@ats.vn");
        // Có users.manage -> được xem danh sách user và khoá user
        mvc.perform(get("/api/v1/rbac/users").principal(principal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("hr@ats.vn"));
        mvc.perform(patch("/api/v1/rbac/users/20/status")
                        .principal(principal)
                        .contentType("application/json")
                        .content("{\"status\":\"LOCKED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userStatus").value("LOCKED"));

        // Không có rbac.manage hoặc audit.view -> bị chặn 403
        mvc.perform(get("/api/v1/rbac/roles").principal(principal))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/rbac/audit-logs").principal(principal))
                .andExpect(status().isForbidden());
    }

    @Test
    void unmappedRouteOnlyNeedsAuthenticationAndAnonymousIsRejected() throws Exception {
        assertTrue(interceptor.preHandle(request("GET", "/api/v1/user/me"), new MockHttpServletResponse(),
                handler(Legacy.class, "any")));

        var ex = assertThrows(ResponseStatusException.class, () -> interceptor.preHandle(
                request("GET", "/api/v1/jobs"), new MockHttpServletResponse(), handler(Legacy.class, "any")));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    // ===================== 3. Quản trị Role, Status & Audit Log =====================

    @Test
    void lockSelfIsRejectedAndLockOtherWritesAuditLog() {
        User adminUser = user(1L, "admin@ats.vn", ATS.enums.Role.ADMIN);
        User other = user(2L, "hr@ats.vn", ATS.enums.Role.RECRUITER);
        when(users.findById(1L)).thenReturn(Optional.of(adminUser));
        when(users.findById(2L)).thenReturn(Optional.of(other));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        assign("hr@ats.vn", recruiter);

        var selfLock = assertThrows(ResponseStatusException.class, () -> adminService.updateUserStatus(
                1L, new UpdateUserStatusRequest(UserStatus.LOCKED), "admin@ats.vn"));
        assertEquals(HttpStatus.BAD_REQUEST, selfLock.getStatusCode());

        UserRolesResponse updated = adminService.updateUserStatus(
                2L, new UpdateUserStatusRequest(UserStatus.LOCKED), "admin@ats.vn");
        assertEquals(UserStatus.LOCKED, updated.userStatus());
        verify(auditLogs).save(argThat(log -> "USER_STATUS_UPDATE".equals(log.getAction())
                && "admin@ats.vn".equals(log.getPerformedBy())));
    }

    @Test
    void assigningCustomRoleInheritingAdminSyncsLegacyAdminEnum() {
        Role superAdmin = role(9L, "SUPER_ADMIN", admin);
        User u = user(5L, "lead@ats.vn", ATS.enums.Role.RECRUITER);
        when(users.findById(5L)).thenReturn(Optional.of(u));
        when(users.findByEmail("lead@ats.vn")).thenReturn(Optional.of(u));
        when(roles.findByName("SUPER_ADMIN")).thenReturn(Optional.of(superAdmin));
        when(userRoles.existsByUserId(5L)).thenReturn(true);
        when(userRoles.findByUserIdAndRoleId(5L, 9L)).thenReturn(Optional.empty());

        UserRole link = new UserRole(u, superAdmin, "admin@ats.vn");
        when(userRoles.findByUserEmail("lead@ats.vn")).thenReturn(List.of(link));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        adminService.assignRole(5L, new AssignRoleRequest("SUPER_ADMIN"), "admin@ats.vn");
        assertEquals(ATS.enums.Role.ADMIN, u.getRole());
    }

    @Test
    void cannotRemoveRbacManageFromAdminRole() {
        when(roles.findById(3L)).thenReturn(Optional.of(admin));
        Permission skillsManage = new Permission("skills.manage", "skills.manage");
        when(permissions.findByCodeIn(Set.of("skills.manage"))).thenReturn(List.of(skillsManage));

        var ex = assertThrows(ResponseStatusException.class, () -> adminService.updateRole(
                3L, new RoleRequest(null, "desc", "RECRUITER", List.of("skills.manage")), "admin@ats.vn"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    // ===================== 4. Row-level & Context-scoped Shared Jobs =====================

    @Test
    void sharedJobEnforcesRowLevelAccessAndViewerVsReviewerContext() {
        User owner = user(1L, "owner@ats.vn", ATS.enums.Role.RECRUITER);
        User colleague = user(2L, "colleague@ats.vn", ATS.enums.Role.RECRUITER);
        User stranger = user(3L, "stranger@ats.vn", ATS.enums.Role.RECRUITER);

        Job job1 = new Job();
        job1.setJobId(100L);
        job1.setTitle("Java Backend");
        job1.setStatus(JobStatus.OPEN);
        job1.setUser(owner);

        Job job2 = new Job();
        job2.setJobId(200L);
        job2.setTitle("Frontend React");
        job2.setStatus(JobStatus.OPEN);
        job2.setUser(owner);

        CVs cvInJob2 = new CVs();
        cvInJob2.setCvId(999L);
        cvInJob2.setJob(job2);

        CVs cvInJob1 = new CVs();
        cvInJob1.setCvId(555L);
        cvInJob1.setJob(job1);

        when(users.findByEmail("owner@ats.vn")).thenReturn(Optional.of(owner));
        when(users.findByEmail("colleague@ats.vn")).thenReturn(Optional.of(colleague));
        when(users.findByEmail("stranger@ats.vn")).thenReturn(Optional.of(stranger));
        when(jobs.findByJobIdAndUserId(100L, 1L)).thenReturn(Optional.of(job1));
        when(jobs.findByJobIdAndUserId(100L, 3L)).thenReturn(Optional.empty());
        when(cvs.findById(999L)).thenReturn(Optional.of(cvInJob2));
        when(cvs.findById(555L)).thenReturn(Optional.of(cvInJob1));

        // Người lạ không phải chủ JD -> không thể chia sẻ JD của owner
        var nonOwnerShare = assertThrows(ResponseStatusException.class, () -> sharedJobService.shareJob(
                100L, new SharedJobService.ShareJobRequest("colleague@ats.vn", JobAccessLevel.VIEWER), "stranger@ats.vn"));
        assertEquals(HttpStatus.NOT_FOUND, nonOwnerShare.getStatusCode());

        // Owner chia sẻ JD 100 cho colleague với mức VIEWER
        when(jobMembers.findByJobIdAndUserId(100L, 2L)).thenReturn(Optional.empty());
        when(jobMembers.save(any(JobMember.class))).thenAnswer(inv -> inv.getArgument(0));
        var memberResp = sharedJobService.shareJob(
                100L, new SharedJobService.ShareJobRequest("colleague@ats.vn", JobAccessLevel.VIEWER), "owner@ats.vn");
        assertEquals(JobAccessLevel.VIEWER, memberResp.accessLevel());

        // Colleague truy cập được JD 100 ở mức VIEWER
        JobMember viewerMembership = new JobMember(job1, colleague, JobAccessLevel.VIEWER, "owner@ats.vn");
        when(jobMembers.findByJobIdAndUserId(100L, 2L)).thenReturn(Optional.of(viewerMembership));
        when(jobService.getJob(100L, 1L)).thenReturn(JobDetailResponse.builder().jobId(100L).title("Java Backend").build());
        assertEquals(JobAccessLevel.VIEWER, sharedJobService.getSharedJob(100L, "colleague@ats.vn").accessLevel());

        // Colleague chỉ là VIEWER -> bị chặn 403 khi đánh giá CV
        CvReviewRequest req = new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Good", 0L);
        var viewerReviewDenied = assertThrows(ResponseStatusException.class, () ->
                sharedJobService.saveReview(100L, 555L, req, "colleague@ats.vn"));
        assertEquals(HttpStatus.FORBIDDEN, viewerReviewDenied.getStatusCode());

        // Chống truy cập chéo JD (IDOR): colleague là thành viên JD 100 nhưng không được đọc CV 999 thuộc JD 200
        var crossJobIdor = assertThrows(ResponseStatusException.class, () ->
                sharedJobService.cvDetail(100L, 999L, "colleague@ats.vn"));
        assertEquals(HttpStatus.NOT_FOUND, crossJobIdor.getStatusCode());

        // Nâng colleague lên REVIEWER -> lưu đánh giá thành công và ghi AuditLog
        viewerMembership.setAccessLevel(JobAccessLevel.REVIEWER);
        when(cvReviewService.save(555L, 1L, req)).thenReturn(
                new CvReviewResponse(555L, 100L, HrReviewStatus.SHORTLISTED, "Good", LocalDateTime.now(), 1L, true, true));
        CvReviewResponse saved = sharedJobService.saveReview(100L, 555L, req, "colleague@ats.vn");
        assertEquals(HrReviewStatus.SHORTLISTED, saved.reviewStatus());
        verify(auditLogs).save(argThat(log -> "SHARED_CV_REVIEW".equals(log.getAction())));

        // Người lạ chưa được chia sẻ JD 100 -> bị từ chối
        when(jobMembers.findByJobIdAndUserId(100L, 3L)).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> sharedJobService.getSharedJob(100L, "stranger@ats.vn"));
    }

    // ---------------- helpers ----------------

    static class Legacy { public void any() {} }

    private static HandlerMethod handler(Class<?> type, String method) throws Exception {
        return new HandlerMethod(type.getDeclaredConstructor().newInstance(), type.getMethod(method));
    }

    private static MockHttpServletRequest request(String method, String pattern) {
        MockHttpServletRequest req = new MockHttpServletRequest(method, pattern);
        req.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);
        return req;
    }

    private static void login(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    private void assign(String email, Role role) {
        UserRole ur = new UserRole();
        ur.setRole(role);
        when(userRoles.findByUserEmail(email)).thenReturn(List.of(ur));
    }

    private static User user(Long id, String email, ATS.enums.Role legacyRole) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName(email);
        u.setRole(legacyRole);
        u.setUserStatus(UserStatus.ACTIVE);
        return u;
    }

    private static Role role(Long id, String name, Role parent, String... codes) {
        Role r = new Role(name, name, true);
        r.setId(id);
        r.setParent(parent);
        for (String c : codes) r.getPermissions().add(new Permission(c, c));
        return r;
    }
}
