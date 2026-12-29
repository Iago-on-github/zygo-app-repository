package com.travel_system.backend_app.repository;

import com.travel_system.backend_app.model.ResponsibleAdult;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.dtos.ProfileRef;
import com.travel_system.backend_app.model.dtos.StudentTokensDTO;
import com.travel_system.backend_app.model.dtos.response.StudentResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InstitutionType;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.projections.MinorResponsibleView;
import com.travel_system.backend_app.projections.StudentMinorView;
import com.travel_system.backend_app.projections.StudentResponsibleRequirementView;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.*;

@Repository
public interface StudentRepository extends JpaRepository<Student, UUID> {
    @Query("SELECT s FROM Student s WHERE s.userAccount.email = :email")
    Optional<Student> findByEmail(@Param("email") String email);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM student_table WHERE telephone = :telephone)", nativeQuery = true)
    boolean existsByTelephoneIgnoringTenant(@Param("telephone") String telephone);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM user_account_table WHERE email = :email)", nativeQuery = true)
    boolean existsByEmailIgnoringTenant(@Param("email") String email);

    @Query(value = "SELECT COUNT(*) FROM student_table WHERE customer_id = :customerId AND left_at IS NULL", nativeQuery = true)
    long countStudentsInThisCustomer(@Param("customerId") UUID customerId);

/*    Optional<Student> findByEmailOrTelephoneAndIdNot(String email, String telephone, UUID id);

    Optional<Student> findByEmailOrTelephone(String email, String telephone);*/

    Page<Student> findAllByStatus(GeneralStatus status, Pageable pageable);

//    Set<String> findByCustomerId(UUID customerId);

    Optional<Student> findByUserAccountId(@Param("userAccountId") UUID userAccountId);

    boolean existsByTelephone(@Param("telephone") String telephone);

    long countByResponsibleAdultId(@Param("responsibleAdultId") UUID responsibleAdultId);

    @Query(value = """
        SELECT s.* FROM student_table s
        JOIN user_account_table ua ON ua.id = s.user_account_id
        LEFT JOIN address_table a ON a.id = s.address_id
        WHERE s.customer_id = :customerId
          AND (CAST(:email AS text) IS NULL OR ua.email = CAST(:email AS text))
          AND (CAST(:name AS text) IS NULL OR similarity(s.name, CAST(:name AS text)) > 0.3)
          AND (CAST(:lastName AS text) IS NULL OR similarity(s.last_name, CAST(:lastName AS text)) > 0.3)
          AND (CAST(:neighborhood AS text) IS NULL OR similarity(a.neighborhood, CAST(:neighborhood AS text)) > 0.3)
          AND ((CAST(:institutionName AS text) IS NULL AND CAST(:institutionType AS text) IS NULL) OR EXISTS (
                SELECT 1 FROM student_enrollment_table e
                JOIN institution_course_table c ON c.id = e.institution_course_id
                JOIN institution_table i ON i.id = c.institution_id
                WHERE e.student_id = s.id
                  AND e.status = 'ACTIVE'
                  AND (CAST(:institutionName AS text) IS NULL
                       OR similarity(i.institution_name, CAST(:institutionName AS text)) > 0.3)
                  AND (CAST(:institutionType AS text) IS NULL
                       OR i.institution_type = CAST(:institutionType AS text))))
          AND (CAST(:shift AS text) IS NULL OR EXISTS (
                SELECT 1 FROM student_shifts ss
                WHERE ss.student_id = s.id AND ss.student_shift = CAST(:shift AS text)))
        ORDER BY
            COALESCE(similarity(s.name, CAST(:name AS text)), 0)
          + COALESCE(similarity(s.last_name, CAST(:lastName AS text)), 0)
          + COALESCE(similarity(a.neighborhood, CAST(:neighborhood AS text)), 0)
          + COALESCE((SELECT MAX(similarity(i.institution_name, CAST(:institutionName AS text)))
                      FROM student_enrollment_table e
                      JOIN institution_course_table c ON c.id = e.institution_course_id
                      JOIN institution_table i ON i.id = c.institution_id
                      WHERE e.student_id = s.id AND e.status = 'ACTIVE'), 0) DESC,
            s.name ASC
        """,
            countQuery = """
        SELECT COUNT(*) FROM student_table s
        JOIN user_account_table ua ON ua.id = s.user_account_id
        LEFT JOIN address_table a ON a.id = s.address_id
        WHERE s.customer_id = :customerId
          AND (CAST(:email AS text) IS NULL OR ua.email = CAST(:email AS text))
          AND (CAST(:name AS text) IS NULL OR similarity(s.name, CAST(:name AS text)) > 0.3)
          AND (CAST(:lastName AS text) IS NULL OR similarity(s.last_name, CAST(:lastName AS text)) > 0.3)
          AND (CAST(:neighborhood AS text) IS NULL OR similarity(a.neighborhood, CAST(:neighborhood AS text)) > 0.3)
          AND ((CAST(:institutionName AS text) IS NULL AND CAST(:institutionType AS text) IS NULL) OR EXISTS (
                SELECT 1 FROM student_enrollment_table e
                JOIN institution_course_table c ON c.id = e.institution_course_id
                JOIN institution_table i ON i.id = c.institution_id
                WHERE e.student_id = s.id
                  AND e.status = 'ACTIVE'
                  AND (CAST(:institutionName AS text) IS NULL
                       OR similarity(i.institution_name, CAST(:institutionName AS text)) > 0.3)
                  AND (CAST(:institutionType AS text) IS NULL
                       OR i.institution_type = CAST(:institutionType AS text))))
          AND (CAST(:shift AS text) IS NULL OR EXISTS (
                SELECT 1 FROM student_shifts ss
                WHERE ss.student_id = s.id AND ss.student_shift = CAST(:shift AS text)))
        """,
            nativeQuery = true)
    Page<Student> findAllByOptionalFilters(
            @Param("customerId") UUID customerId,
            @Param("email") String email,
            @Param("name") String name,
            @Param("lastName") String lastName,
            @Param("neighborhood") String neighborhood,
            @Param("institutionName") String institutionName,
            @Param("institutionType") String institutionType,
            @Param("shift") String shift,
            Pageable pageable);

    @Query(value = """
        SELECT s.* FROM student_table s
        WHERE s.customer_id = :customerId
          AND EXISTS (
                SELECT 1 FROM student_enrollment_table e
                JOIN institution_course_table c ON c.id = e.institution_course_id
                WHERE e.student_id = s.id
                  AND e.status = 'ACTIVE'
                  AND c.institution_id = :institutionId
                  AND (:filterByCourses = false OR c.id IN (:courseIds)))
        ORDER BY s.name ASC
        """,
            countQuery = """
        SELECT COUNT(*) FROM student_table s
        WHERE s.customer_id = :customerId
          AND EXISTS (
                SELECT 1 FROM student_enrollment_table e
                JOIN institution_course_table c ON c.id = e.institution_course_id
                WHERE e.student_id = s.id
                  AND e.status = 'ACTIVE'
                  AND c.institution_id = :institutionId
                  AND (:filterByCourses = false OR c.id IN (:courseIds)))
        """,
            nativeQuery = true)
    Page<Student> findAllByInstitution(
            @Param("customerId") UUID customerId,
            @Param("institutionId") UUID institutionId,
            @Param("filterByCourses") boolean filterByCourses,
            @Param("courseIds") Collection<UUID> courseIds,
            Pageable pageable);

    Optional<Student> findByCpf(@Param("cpf") String cpf);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM student_table WHERE user_account_id = :userAccountId)", nativeQuery = true)
    boolean existsByUserAccountIdIgnoringTenant(@Param("userAccountId") UUID userAccountId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM student_table WHERE cpf = :cpf)", nativeQuery = true)
    boolean existsByCpfIgnoringTenant(String cpf);

    @Query("SELECT s FROM Student s WHERE s.id = :studentId AND s.responsibleAdult.userAccount.id = :id")
    Optional<Student> findLinkedToResponsible(UUID studentId, UUID id);

    @Query("SELECT s.id FROM Student s WHERE s.status = ACTIVE AND s.customerId = :customerId")
    List<UUID> findActiveIds(UUID customerId);

    @Query("""
    SELECT ra.userAccount.id
      FROM ResponsibleAdult ra
      JOIN ra.students s
     WHERE s.id = :studentId
       AND ra.userAccount IS NOT NULL
    """)
    List<UUID> findResponsibleUserAccountIds(@Param("studentId") UUID studentId);

    @Query("SELECT s.id FROM Student s WHERE s.userAccount.id = :userAccountId")
    Optional<UUID> findIdByUserAccountId(@Param("userAccountId") UUID userAccountId);

    @Query("SELECT s.id AS ownerId, s.customerId AS customerId FROM Student s WHERE s.userAccount.id = :userAccountId")
    Optional<ProfileRef> findProfileRefByUserId(@Param("userAccountId") UUID userAccountId);

    @Query("SELECT s.birthdate FROM Student s WHERE s.id = :studentId")
    LocalDate findBirthDateById(@Param("studentId") UUID studentId);

    @Query("""
        SELECT s.birthdate AS birthDate,
               s.withoutResponsibleSince AS withoutResponsibleSince,
               CASE WHEN s.responsibleAdult IS NOT NULL THEN true ELSE false END AS hasResponsible
        FROM Student s
        WHERE s.id = :studentId
          AND s.customerId = :customerId
        """)
    Optional<StudentMinorView> findMinorViewById(@Param("studentId") UUID studentId, @Param("customerId") UUID customerId);

    @Query("SELECT s.userAccount.email FROM Student s WHERE s.id = :studentId")
    String findEmailById(@Param("studentId") UUID studentId);

    @Query("""
        SELECT s.name AS studentName,
               s.birthdate AS birthdate,
               s.customerId AS customerId,
               ua.email AS responsibleEmail
        FROM Student s
        JOIN s.responsibleAdult ra
        JOIN ra.userAccount ua
        WHERE s.id = :studentId
        """)
    Optional<MinorResponsibleView> findMinorResponsibleView(@Param("studentId") UUID studentId);

    @Query("""
        SELECT s.id AS studentId, s.userAccount.id AS userAccountId, s.customerId AS customerId, s.birthdate AS birthdate, 
                s.withoutResponsibleSince AS withoutResponsibleSince, c.requireResponsibleForMinorSince AS requireResponsibleForMinorSince, s.minorResponsibleWarningStage AS minorResponsibleWarningStage,
                        s.minorResponsibleWarnedLimitDate AS minorResponsibleWarnedLimitDate
        FROM Student s                        
        JOIN Customer c ON s.customerId = c.id         
             WHERE c.requireResponsibleForMinor = TRUE 
             AND s.responsibleAdult IS NULL
             AND s.birthdate > :minorBirthDate          
             AND s.userAccount.anonymizedAt IS NULL
                """)
    List<StudentResponsibleRequirementView> findResponsibleRequirementCandidates(@Param("minorBirthDate") LocalDate minorBirthDate);

    boolean existsByIdAndUserAccountIdAndStatus(UUID profileId, UUID userAccountId, GeneralStatus generalStatus);

    @Query("SELECT s.id FROM Student s WHERE s.customerId = :customerId")
    List<UUID> findAllByCustomerId(@Param("customerId") UUID customerId);
}
