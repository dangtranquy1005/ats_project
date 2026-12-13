package ATS.rbac.entity;

import ATS.entities.Job;
import ATS.entities.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Bảng chia sẻ quyền truy cập theo từng JD (Row-level + Context-scoped RBAC — mục 5.3 & 6.3.1).
 * Một user có thể là chủ sở hữu ở JD này nhưng chỉ là VIEWER hoặc REVIEWER ở JD khác.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tbl_job_members",
        uniqueConstraints = @UniqueConstraint(name = "uk_job_member", columnNames = {"job_id", "user_id"}))
public class JobMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private Job job;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_level", nullable = false, length = 20)
    private JobAccessLevel accessLevel = JobAccessLevel.VIEWER;

    @Column(name = "granted_by", nullable = false, length = 255)
    private String grantedBy;

    @Column(name = "granted_at", nullable = false)
    private LocalDateTime grantedAt = LocalDateTime.now();

    public JobMember(Job job, User user, JobAccessLevel accessLevel, String grantedBy) {
        this.job = job;
        this.user = user;
        this.accessLevel = accessLevel;
        this.grantedBy = grantedBy;
    }
}
