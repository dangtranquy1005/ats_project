package ATS.enums;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Giữ nguyên thứ tự RECRUITER (0), ADMIN (1) để tương thích dữ liệu enum hiện có trong PostgreSQL.
 */
public enum Role {
    RECRUITER(EnumSet.of(
            Permission.SKILL_READ,
            Permission.JOB_READ,
            Permission.JOB_WRITE,
            Permission.CV_READ,
            Permission.CV_UPLOAD,
            Permission.CV_DELETE,
            Permission.CV_REVIEW,
            Permission.SCORING_RUN,
            Permission.SCORING_EXPORT
    )),
    ADMIN(EnumSet.allOf(Permission.class)),
    HIRING_MANAGER(EnumSet.of(
            Permission.SKILL_READ,
            Permission.JOB_READ,
            Permission.CV_READ,
            Permission.CV_REVIEW,
            Permission.SCORING_EXPORT
    ));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = java.util.Collections.unmodifiableSet(permissions);
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public Set<String> getPermissionNames() {
        return permissions.stream().map(Enum::name).collect(Collectors.toUnmodifiableSet());
    }

    public boolean hasPermission(Permission permission) {
        return permission != null && permissions.contains(permission);
    }
}
