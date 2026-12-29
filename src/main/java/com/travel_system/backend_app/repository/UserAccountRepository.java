package com.travel_system.backend_app.repository;

import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.projections.UserAccountInactivityView;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.util.*;

@Repository
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    UserAccount findUserByEmail(String email);

    @Query(value = "SELECT * FROM user_account_table u WHERE u.email = :email", nativeQuery = true)
    Optional<UserAccount> findByEmailForAuthentication(@Param("email") String email);

    /*
    * useraccount nao tem customerId, o nome "ignoringTenant" serve apenas para deixar mais explicíto, mas nao é nativequery
    * */
    @Query("SELECT COUNT (u) > 0 FROM UserAccount u WHERE u.id = :userAccountId")
    boolean existsByUserAccountIdIgnoringTenant(@Param("userAccountId") UUID userAccountId);

    boolean existsByEmail(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE) // impede que outras transações leiam, atualizem ou excluam os dados bloqueados até que a transação atual seja confirmada ou rolada
    @Query("SELECT u FROM UserAccount u WHERE u.email = :email")
    Optional<UserAccount> findByEmailForUpdate(@Param("email") String email);

    @Modifying
    @Query("UPDATE UserAccount u SET u.lastActivityAt = :lastActivityAt WHERE u.id = :userAccountId AND u.lastActivityAt IS NULL " +
            "OR u.lastActivityAt < :twentyFourHoursAgo")
    int recordUserLastActivity(@Param("userAccountId") UUID userAccountId, @Param("lastActivityAt") Instant lastActivityAt, @Param("twentyFourHoursAgo") Instant twentyFourHoursAgo);

    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN TRUE ELSE FALSE END FROM UserAccount u WHERE u.id = :userAccountId AND u.inactiveAt IS NOT NULL")
    boolean existsInactiveUserById(@Param("userAccountId") UUID userAccountId);

    @Modifying
    @Query("UPDATE UserAccount u SET u.inactiveAt = NULL WHERE u.inactiveAt IS NOT NULL AND u.id = :userAccountId")
    int clearInactiveAtByUserId(@Param("userAccountId") UUID userAccountId);

    @Query("SELECT u.userAccountType FROM UserAccount u WHERE u.id = :userAccountId")
    UserAccountType findUserTypeByUserId(UUID userAccountId, Collection<UserAccountType> types);

    @Query("""
        SELECT u.id AS userAccountId,
               u.userAccountType AS userAccountType,
                COALESCE(
                    (SELECT s.customerId FROM Student s WHERE s.userAccount.id = u.id),
                    (SELECT d.customerId FROM Driver d WHERE d.userAccount.id = u.id),
                    (SELECT r.customerId FROM ResponsibleAdult r WHERE r.userAccount.id = u.id)
                ) AS customerId,
                COALESCE(
                    (SELECT s.id FROM Student s WHERE s.userAccount.id = u.id),
                    (SELECT d.id FROM Driver d WHERE d.userAccount.id = u.id),
                    (SELECT r.id FROM ResponsibleAdult r WHERE r.userAccount.id = u.id)
                ) AS ownerId,
               u.inactivityStage AS inactivityStage,
               u.inactivityStageAt AS inactivityStageAt,
               u.lastActivityAt AS lastActivityAt,
               u.inactiveAt AS inactiveAt
        FROM UserAccount u
        WHERE u.userAccountType IN :types
          AND u.lastActivityAt <= :threshold
          AND u.anonymizedAt IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM ResponsibleAdult ra
              WHERE ra.userAccount.id = u.id
                AND ra.students IS NOT EMPTY
          )
        """)
    List<UserAccountInactivityView> findInactivityCandidates(@Param("threshold") Instant threshold,
                                                             @Param("types") Collection<UserAccountType> types);

    @Query("SELECT CASE WHEN u.anonymizedAt IS NOT NULL THEN TRUE ELSE FALSE END FROM UserAccount u WHERE u.id = :userAccountId")
    boolean existsAnonymizedAtById(@Param("userAccountId") UUID userAccountId);

    /*
    * varre as entidades elegíveis através de sql nativo para buscar um telephone que corresponda
    * retorna o id da conta em uma list e o service aplica as regras de negócio para lidar com duplicatas
    * */
    @Query(value = """
        SELECT user_account_id FROM student_table WHERE telephone = :phone AND user_account_id IS NOT NULL 
                UNION ALL
        SELECT user_account_id FROM driver_table WHERE telephone = :phone AND user_account_id IS NOT NULL 
                UNION ALL
        SELECT user_account_id FROM responsible_adult_table WHERE telephone = :phone AND user_account_id IS NOT NULL 
                UNION ALL       
        SELECT user_account_id FROM administrator_table WHERE telephone = :phone AND user_account_id IS NOT NULL        
                """, nativeQuery = true)
    List<UUID> findUserProfileByTelephone(@Param("phone") String phone);

    @Query(value = """
        SELECT user_account_id FROM student_table WHERE customer_id = :customerId AND user_account_id IS NOT NULL 
                UNION ALL
        SELECT user_account_id FROM driver_table WHERE customer_id = :customerId AND user_account_id IS NOT NULL 
                UNION ALL
        SELECT user_account_id FROM responsible_adult_table WHERE customer_id = :customerId AND user_account_id IS NOT NULL 
                UNION ALL       
        SELECT user_account_id FROM administrator_table WHERE customer_id = :customerId AND user_account_id IS NOT NULL        
                """, nativeQuery = true)
    List<UUID> findAllUserProfileByCustomerId(@RequestParam("customerId") UUID customerId);
}
