package ATS.rbac;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static ATS.rbac.PermissionCodes.*;

/**
 * Bảng ánh xạ "HTTP method + route" -> Permission cho các Controller ĐÃ CÓ của dự án.
 * <p>
 * Thay vì sửa từng Controller cũ để gắn annotation, toàn bộ quy tắc được TẬP TRUNG ở một chỗ
 * (khuyến nghị ở mục 7.2: tránh gắn cứng Role rải rác khắp code). Route dùng đúng pattern khai báo
 * trong @RequestMapping/@GetMapping... (VD "/api/v1/jobs/{id}").
 * <p>
 * Controller viết MỚI thì nên dùng {@link RequirePermission} trực tiếp trên method.
 */
@Component
public class EndpointPermissionRegistry {

    private final Map<String, String> rules = new LinkedHashMap<>();

    public EndpointPermissionRegistry() {
        // ===== JobController & JobImportController =====
        rule("GET", "/api/v1/jobs", JOBS_VIEW);
        rule("GET", "/api/v1/jobs/{id}", JOBS_VIEW);
        rule("GET", "/api/v1/jobs/{id}/skills", JOBS_VIEW);
        rule("GET", "/api/v1/jobs/{id}/scoring-config", JOBS_VIEW);
        rule("POST", "/api/v1/jobs", JOBS_CREATE);
        rule("POST", "/api/v1/jobs/import-pdf", JOBS_IMPORT);
        rule("PUT", "/api/v1/jobs/{id}", JOBS_EDIT);
        rule("PATCH", "/api/v1/jobs/{id}/status", JOBS_EDIT);
        rule("PUT", "/api/v1/jobs/{id}/skills", JOBS_EDIT);
        rule("PUT", "/api/v1/jobs/{id}/scoring-config", JOBS_EDIT);
        rule("DELETE", "/api/v1/jobs/{id}", JOBS_DELETE);

        // ===== CvController =====
        rule("POST", "/api/v1/cvs/upload", CVS_UPLOAD);
        rule("POST", "/api/v1/cvs/{id}/retry", CVS_UPLOAD);
        rule("GET", "/api/v1/cvs", CVS_VIEW);
        rule("GET", "/api/v1/cvs/{id}", CVS_VIEW);
        rule("GET", "/api/v1/cvs/{id}/status", CVS_VIEW);
        rule("GET", "/api/v1/cvs/{id}/file", CVS_VIEW);
        rule("GET", "/api/v1/cvs/{id}/review", CVS_VIEW);
        rule("PUT", "/api/v1/cvs/{id}/review", CVS_REVIEW);
        rule("DELETE", "/api/v1/cvs/{id}", CVS_DELETE);
        rule("POST", "/api/v1/cvs/extract-test", CVS_EXTRACT_TEST);

        // ===== ScoringController =====
        rule("POST", "/api/v1/jobs/{id}/rescore", SCORING_RUN);
        rule("GET", "/api/v1/jobs/{id}/ranking", RANKING_VIEW);
        rule("GET", "/api/v1/jobs/{id}/scoring-status", RANKING_VIEW);
        rule("GET", "/api/v1/jobs/{id}/ranking/export", RANKING_EXPORT);
        rule("GET", "/api/v1/cvs/{id}/match", RANKING_VIEW);

        // ===== SkillController =====
        rule("GET", "/api/v1/skills", SKILLS_VIEW);
        rule("GET", "/api/v1/skill-categories", SKILLS_VIEW);
        rule("GET", "/api/v1/skills/{id}/aliases", SKILLS_VIEW);
        rule("POST", "/api/v1/skills", SKILLS_MANAGE);
        rule("PUT", "/api/v1/skills/{id}", SKILLS_MANAGE);
        rule("DELETE", "/api/v1/skills/{id}", SKILLS_MANAGE);
        rule("POST", "/api/v1/skills/{id}/aliases", SKILLS_MANAGE);
        rule("DELETE", "/api/v1/skills/{id}/aliases/{aliasId}", SKILLS_MANAGE);
        rule("POST", "/api/v1/skill-categories", SKILLS_MANAGE);
        rule("PUT", "/api/v1/skill-categories/{id}", SKILLS_MANAGE);
        rule("DELETE", "/api/v1/skill-categories/{id}", SKILLS_MANAGE);

        // ===== UnknownSkillController =====
        rule("GET", "/api/v1/unknown-skills", UNKNOWN_SKILLS_VIEW);

        // /api/v1/user/create, /login: công khai; /api/v1/user/me: chỉ cần đăng nhập -> không cần rule.
    }

    private void rule(String method, String pattern, String permission) {
        rules.put(key(method, pattern), permission);
    }

    /** @return Permission cần có, hoặc null nếu route không nằm trong bảng ánh xạ. */
    public String find(String method, String pattern) {
        if (method == null || pattern == null) return null;
        return rules.get(key(method, pattern));
    }

    public Map<String, String> all() {
        return Collections.unmodifiableMap(rules);
    }

    private static String key(String method, String pattern) {
        String p = pattern.startsWith("/") ? pattern : "/" + pattern;
        if (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return method.toUpperCase() + " " + p;
    }
}
