package ATS.security;

import ATS.controller.*;
import ATS.dto.*;
import ATS.entities.User;
import ATS.enums.JobStatus;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import ATS.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AdminUserController.class,
        SkillController.class,
        UnknownSkillController.class,
        JobController.class,
        JobImportController.class,
        CvController.class,
        ScoringController.class,
        UserController.class
})
@Import({SecurityConfig.class, TokenProvider.class, CustomUserDetailsService.class})
@TestPropertySource(properties = {
        "jwt.secret=404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
        "jwt.expiration=3600000"
})
class RbacSecurityTests {
    @Autowired MockMvc mvc;
    @Autowired TokenProvider tokens;
    @Autowired CustomUserDetailsService userDetailsService;

    @MockitoBean UserRepository userRepository;
    @MockitoBean UserService userService;
    @MockitoBean AdminUserService adminUserService;
    @MockitoBean SkillManagementService skillService;
    @MockitoBean UnknownSkillQuery unknownSkillQuery;
    @MockitoBean JobService jobService;
    @MockitoBean JobPdfImportService jobPdfImportService;
    @MockitoBean CvUploadService cvUploadService;
    @MockitoBean PdfTextExtractor pdfTextExtractor;
    @MockitoBean CvUploadTransactions cvUploadTransactions;
    @MockitoBean CvPdfWorker cvPdfWorker;
    @MockitoBean CvNlpWorker cvNlpWorker;
    @MockitoBean CvQueryService cvQueryService;
    @MockitoBean FileStorageService fileStorageService;
    @MockitoBean UploadCleanupWorker uploadCleanupWorker;
    @MockitoBean CvReviewService cvReviewService;
    @MockitoBean ScoringService scoringService;
    @MockitoBean RecruitmentAccess recruitmentAccess;

    private User admin;
    private User recruiter;
    private User hiringManager;
    private User lockedUser;

    @BeforeEach
    void setUp() {
        admin = user(1L, "admin@ats.local", Role.ADMIN, UserStatus.ACTIVE);
        recruiter = user(2L, "recruiter@ats.local", Role.RECRUITER, UserStatus.ACTIVE);
        hiringManager = user(3L, "hm@ats.local", Role.HIRING_MANAGER, UserStatus.ACTIVE);
        lockedUser = user(4L, "locked@ats.local", Role.RECRUITER, UserStatus.LOCKED);

        for (User u : List.of(admin, recruiter, hiringManager, lockedUser)) {
            when(userRepository.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
            when(userService.findByEmail(u.getEmail())).thenReturn(u);
        }

        when(adminUserService.list(anyString(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResponse.<AdminUserResponse>builder().content(List.of()).pageNumber(0).pageSize(20)
                        .totalElements(0L).totalPages(0).isFirst(true).isLast(true).build());
        when(adminUserService.create(any()))
                .thenReturn(new AdminUserResponse(5L, "New HM", "hm2@ats.local", Role.HIRING_MANAGER, UserStatus.ACTIVE, null, null));
        when(adminUserService.updateRole(eq(2L), eq(Role.HIRING_MANAGER), eq(1L)))
                .thenReturn(new AdminUserResponse(2L, "recruiter@ats.local", "recruiter@ats.local", Role.HIRING_MANAGER, UserStatus.ACTIVE, null, null));
        when(adminUserService.updateStatus(eq(2L), eq(UserStatus.LOCKED), eq(1L)))
                .thenReturn(new AdminUserResponse(2L, "recruiter@ats.local", "recruiter@ats.local", Role.RECRUITER, UserStatus.LOCKED, null, null));
        when(jobPdfImportService.analyze(any()))
                .thenReturn(new JobDraftResponse("Java", "Desc", 2, "UNIVERSITY", List.of(), List.of(), null, null));
        when(cvQueryService.list(anyLong(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new CvQueueResponse(List.of(), 0, 10, 0L, 0, java.util.Map.of()));
        when(cvUploadTransactions.retry(anyLong(), any()))
                .thenReturn(CvStatusResponse.builder().cvId(1L).status(ATS.enums.CVStatus.PENDING).textExtracted(false).build());
        when(userService.RegisterUser(any())).thenReturn(user(10L, "new@ats.local", Role.RECRUITER, UserStatus.ACTIVE));
        when(skillService.search(anyString())).thenReturn(List.of());
        when(unknownSkillQuery.list(anyInt(), anyInt(), anyString()))
                .thenReturn(PageResponse.<UnknownSkillQuery.Item>builder().content(List.of()).pageNumber(0).pageSize(25)
                        .totalElements(0L).totalPages(0).isFirst(true).isLast(true).build());
        when(jobService.listJobsByUserId(any(), any())).thenReturn(Page.empty());
        when(jobService.createJob(any(), anyLong())).thenReturn(JobResponse.builder().jobId(10L).title("Java Dev").status(JobStatus.OPEN).build());
        when(scoringService.getRanking(anyLong(), any(), any(), any()))
                .thenReturn(PageResponse.<RankingItem>builder().content(List.of()).pageNumber(0).pageSize(20)
                        .totalElements(0L).totalPages(0).isFirst(true).isLast(true).build());
        when(scoringService.rescore(anyLong(), any()))
                .thenReturn(RescoreResult.builder().jobId(10L).totalCvs(0).updatedCvs(0).failedCvs(0).build());
        when(cvReviewService.save(anyLong(), any(), any()))
                .thenReturn(new CvReviewResponse(1L, 10L, ATS.enums.HrReviewStatus.SHORTLISTED, "OK", null, 1L, true, true));

        // RecruitmentAccess được mock vì đây là slice @WebMvcTest chỉ nạp tầng web.
        // Stub bám theo hành vi thật: người không phải ADMIN chỉ thao tác trên bản ghi của mình.
        when(recruitmentAccess.currentUser(any())).thenAnswer(actorFor(0));
        when(recruitmentAccess.jobOwnerScope(anyLong(), any())).thenAnswer(actorIdFor(1));
        when(recruitmentAccess.cvOwnerScope(anyLong(), any())).thenAnswer(actorIdFor(1));
    }

    private org.mockito.stubbing.Answer<User> actorFor(int authenticationIndex) {
        return invocation -> userRepository.findByEmail(
                ((org.springframework.security.core.Authentication) invocation.getArgument(authenticationIndex))
                        .getName()).orElseThrow();
    }

    private org.mockito.stubbing.Answer<Long> actorIdFor(int authenticationIndex) {
        return invocation -> userRepository.findByEmail(
                ((org.springframework.security.core.Authentication) invocation.getArgument(authenticationIndex))
                        .getName()).orElseThrow().getId();
    }

    private User user(Long id, String email, Role role, UserStatus status) {
        User u = new User();
        u.setId(id);
        u.setFullName(email);
        u.setEmail(email);
        u.setPasswordHash("unused");
        u.setRole(role);
        u.setUserStatus(status);
        return u;
    }

    private String bearer(User user) {
        UserDetails details = org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail()).password("unused").authorities(user.getRole().name()).build();
        return "Bearer " + tokens.generateToken(new UsernamePasswordAuthenticationToken(details, null));
    }

    @Test
    void securityFilter_khiKhongCoJwtHoacTaiKhoanBiKhoa_traVe401() throws Exception {
        // Arrange
        String lockedJwt = "Bearer " + tokens.generateToken(new UsernamePasswordAuthenticationToken(
                org.springframework.security.core.userdetails.User.withUsername(lockedUser.getEmail())
                        .password("unused").authorities("RECRUITER").build(), null));

        // Act
        ResultActions anonymousRequest = mvc.perform(get("/api/v1/jobs"));
        ResultActions anonymousAdminRequest = mvc.perform(get("/api/v1/admin/users"));
        ResultActions lockedRequest = mvc.perform(get("/api/v1/jobs").header(HttpHeaders.AUTHORIZATION, lockedJwt));

        // Assert
        anonymousRequest.andExpect(status().isUnauthorized());
        anonymousAdminRequest.andExpect(status().isUnauthorized());
        lockedRequest.andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoints_khiNguoiDungLaAdmin_choPhepQuanLyUserVaKyNang() throws Exception {
        // Arrange
        String jwt = bearer(admin);

        // Act
        ResultActions me = mvc.perform(get("/api/v1/user/me").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions listUsers = mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions createUser = mvc.perform(post("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"New HM\",\"email\":\"hm2@ats.local\",\"password\":\"StrongPass1!\",\"role\":\"HIRING_MANAGER\"}"));
        ResultActions updateRole = mvc.perform(patch("/api/v1/admin/users/2/role").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"HIRING_MANAGER\"}"));
        ResultActions updateStatus = mvc.perform(patch("/api/v1/admin/users/2/status").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"LOCKED\"}"));
        ResultActions unknownSkills = mvc.perform(get("/api/v1/unknown-skills").header(HttpHeaders.AUTHORIZATION, jwt));

        // Assert
        me.andExpect(status().isOk())
                .andExpect(jsonPath("$.result.role").value("ADMIN"))
                .andExpect(jsonPath("$.result.permissions").isArray());
        listUsers.andExpect(status().isOk());
        createUser.andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("HIRING_MANAGER"));
        updateRole.andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("HIRING_MANAGER"));
        updateStatus.andExpect(status().isOk())
                .andExpect(jsonPath("$.userStatus").value("LOCKED"));
        unknownSkills.andExpect(status().isOk());
    }

    @Test
    void publicRegistration_khiDuLieuHopLe_taoRecruiterVaRecruiterImportVaRetryDuoc() throws Exception {
        // Arrange
        String jwt = bearer(recruiter);

        // Act
        ResultActions invalidRegistration = mvc.perform(post("/api/v1/user/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullname\":\"Bad\",\"email\":\"not-an-email\",\"password\":\"123\"}"));
        ResultActions validRegistration = mvc.perform(post("/api/v1/user/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullname\":\"User Mới\",\"email\":\"new@ats.local\",\"password\":\"StrongPass1!\",\"role\":\"ADMIN\"}"));
        ResultActions importJd = mvc.perform(multipart("/api/v1/jobs/import-pdf")
                .file(new MockMultipartFile("file", "jd.pdf", "application/pdf", new byte[]{1}))
                .header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions retryCv = mvc.perform(post("/api/v1/cvs/1/retry").header(HttpHeaders.AUTHORIZATION, jwt));

        // Assert
        invalidRegistration.andExpect(status().isBadRequest());
        validRegistration.andExpect(status().isCreated())
                .andExpect(jsonPath("$.result.role").value("RECRUITER"));
        importJd.andExpect(status().isOk());
        retryCv.andExpect(status().isAccepted());
    }

    @Test
    void recruiterEndpoints_khiGoiApiQuanTri_traVe403NhungVanTuyenDungDuoc() throws Exception {
        // Arrange
        String jwt = bearer(recruiter);

        // Act
        ResultActions listUsers = mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions createSkill = mvc.perform(post("/api/v1/skills").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"canonicalName\":\"Rust\",\"skillType\":\"TECHNICAL\"}"));
        ResultActions unknownSkills = mvc.perform(get("/api/v1/unknown-skills").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions createJob = mvc.perform(post("/api/v1/jobs").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Java Dev\"}"));
        ResultActions rescore = mvc.perform(post("/api/v1/jobs/10/rescore").header(HttpHeaders.AUTHORIZATION, jwt));

        // Assert
        listUsers.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").exists());
        createSkill.andExpect(status().isForbidden());
        unknownSkills.andExpect(status().isForbidden());
        createJob.andExpect(status().isCreated());
        rescore.andExpect(status().isOk());
    }

    @Test
    void hiringManagerEndpoints_theoPhamViSoHuu_choPhepTuyenDungNhungChanQuanTriUser() throws Exception {
        // Arrange
        String jwt = bearer(hiringManager);

        // Act
        ResultActions jobs = mvc.perform(get("/api/v1/jobs").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions cvs = mvc.perform(get("/api/v1/cvs?jobId=10").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions ranking = mvc.perform(get("/api/v1/jobs/10/ranking").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions export = mvc.perform(get("/api/v1/jobs/10/ranking/export").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions review = mvc.perform(put("/api/v1/cvs/1/review").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reviewStatus\":\"SHORTLISTED\",\"note\":\"OK\",\"expectedVersion\":0}"));
        ResultActions importPdf = mvc.perform(multipart("/api/v1/jobs/import-pdf")
                .file(new MockMultipartFile("file", "jd.pdf", "application/pdf", new byte[]{1}))
                .header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions retryCv = mvc.perform(post("/api/v1/cvs/1/retry").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions createJob = mvc.perform(post("/api/v1/jobs").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Blocked\"}"));
        ResultActions updateConfig = mvc.perform(put("/api/v1/jobs/10/scoring-config").header(HttpHeaders.AUTHORIZATION, jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"jaccardWeight\":0.5,\"cosineWeight\":0.3,\"educationWeight\":0.2}"));
        ResultActions uploadCv = mvc.perform(multipart("/api/v1/cvs/upload")
                .file(new MockMultipartFile("files", "cv.pdf", "application/pdf", new byte[]{1}))
                .param("jobId", "10")
                .header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions deleteCv = mvc.perform(delete("/api/v1/cvs/1").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions rescore = mvc.perform(post("/api/v1/jobs/10/rescore").header(HttpHeaders.AUTHORIZATION, jwt));
        ResultActions adminUsers = mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, jwt));

        // Assert
        jobs.andExpect(status().isOk());
        cvs.andExpect(status().isOk());
        ranking.andExpect(status().isOk());
        export.andExpect(status().isOk());
        review.andExpect(status().isOk());
        importPdf.andExpect(status().isForbidden());
        // Retry chỉ yêu cầu đăng nhập; quyền truy cập được giới hạn theo chủ sở hữu hồ sơ
        // qua RecruitmentAccess.cvOwnerScope nên Hiring Manager nhận 202 như các vai trò khác.
        retryCv.andExpect(status().isAccepted());
        // Upstream chuyển RBAC từ chặn theo vai trò sang kiểm soát theo chủ sở hữu:
        // Hiring Manager vẫn thao tác tuyển dụng được, RecruitmentAccess giới hạn phạm vi dữ liệu.
        createJob.andExpect(status().isCreated());
        updateConfig.andExpect(status().isOk());
        uploadCv.andExpect(status().isAccepted());
        deleteCv.andExpect(status().isNoContent());
        rescore.andExpect(status().isOk());
        adminUsers.andExpect(status().isForbidden());
    }
}
