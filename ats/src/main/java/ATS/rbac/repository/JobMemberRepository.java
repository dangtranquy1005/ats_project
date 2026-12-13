package ATS.rbac.repository;

import ATS.rbac.entity.JobMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface JobMemberRepository extends JpaRepository<JobMember, Long> {

    @Query("SELECT m FROM JobMember m JOIN FETCH m.job j JOIN FETCH j.user WHERE m.user.id = :userId ORDER BY j.jobId DESC")
    List<JobMember> findByUserId(@Param("userId") Long userId);

    @Query("SELECT m FROM JobMember m JOIN FETCH m.user WHERE m.job.jobId = :jobId ORDER BY m.id")
    List<JobMember> findByJobId(@Param("jobId") Long jobId);

    @Query("SELECT m FROM JobMember m JOIN FETCH m.job j JOIN FETCH j.user WHERE j.jobId = :jobId AND m.user.id = :userId")
    Optional<JobMember> findByJobIdAndUserId(@Param("jobId") Long jobId, @Param("userId") Long userId);
}
