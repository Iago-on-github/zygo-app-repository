package com.travel_system.backend_app.repository;

import com.travel_system.backend_app.model.PushNotificationDeviceToken;
import com.travel_system.backend_app.model.enums.Shift;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.keyvalue.repository.config.QueryCreatorType;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Repository
public interface PushNotificationDeviceTokenRepository extends JpaRepository<PushNotificationDeviceToken, UUID> {
    Optional<PushNotificationDeviceToken> findByToken(String token);

    /*
    * transactional aqui vai criar uma transição curta e específica somente para o update
    * o requires new vai garantir uma transição nova e própria, mesmo se o método for chamado dentro de outro contexto transacional
    * */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying // Indica que é uma operação de escrita (UPDATE/DELETE)
    @Query("UPDATE PushNotificationDeviceToken t SET t.active = false, t.deactivatedAt = :now WHERE t.token IN :tokens")
    int deactivateTokensByValue(@Param("tokens") Collection<String> tokens, @Param("now") Instant now);

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Student s
              WHERE s.id = :studentId
                AND s.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensBySpecificStudent(
            @Param("studentId") UUID studentId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Student s
              WHERE s.customerId = :customerId
                AND s.userAccount = dt.userAccount
          )
        """)
    Set<String> findTokensByCustomerIdStudents(
            @Param("customerId") UUID customerId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Driver d
              WHERE d.customerId = :customerId
                AND d.userAccount = dt.userAccount
          )
        """)
    Set<String> findTokensByCustomerIdDrivers(
            @Param("customerId") UUID customerId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Administrator a
              WHERE a.customerId = :customerId
                AND a.userAccount = dt.userAccount
          )
        """)
    Set<String> findTokensByCustomerIdAdmins(
            @Param("customerId") UUID customerId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM ResponsibleAdult r
              WHERE r.customerId = :customerId
                AND r.userAccount = dt.userAccount
          )
        """)
    Set<String> findTokensByCustomerIdResponsibles(
            @Param("customerId") UUID customerId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Student s
              JOIN s.responsibleAdult r
              WHERE s.id = :studentId
                AND r.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensByStudentResponsible(
            @Param("studentId") UUID studentId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Driver d
              WHERE d.id = :driverId
                AND d.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensBySpecificDriver(
            @Param("driverId") UUID driverId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Travel t
              JOIN t.studentTravels st
              JOIN st.student s
              WHERE t.id = :travelId
                AND s.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensByTravelId(
            @Param("travelId") UUID travelId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Student s
              WHERE s.customerId = :customerId
                AND :shift MEMBER OF s.studentShift
                AND s.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensByCustomerAndShift(
            @Param("customerId") UUID customerId,
            @Param("shift") Shift shift
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Travel t
              JOIN t.studentTravels st
              JOIN st.student s
              JOIN s.responsibleAdult r
              WHERE t.id = :travelId
                AND r.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensByTravelResponsibles(
            @Param("travelId") UUID travelId
    );

    @Query("""
        SELECT DISTINCT dt.token
        FROM PushNotificationDeviceToken dt
        WHERE dt.active = TRUE
          AND EXISTS (
              SELECT 1
              FROM Travel t
              JOIN t.studentTravels st
              JOIN st.student s
              WHERE t.id = :travelId
                AND st.embark = TRUE
                AND s.userAccount = dt.userAccount
          )
        """)
    Set<String> findActiveTokensByTravelIdAndEmbarkTrue(
            @Param("travelId") UUID travelId
    );

    @Query("SELECT DISTINCT dt.token FROM PushNotificationDeviceToken dt WHERE dt.active = TRUE AND EXISTS( SELECT 1 FROM Administrator adm WHERE adm.id = :adminId AND adm.userAccount.id = dt.userAccount.id)")
    Set<String> findActiveTokensBySpecificAdmin(UUID adminId);

    @Query("SELECT DISTINCT dt.token FROM PushNotificationDeviceToken dt WHERE dt.active = TRUE AND EXISTS (SELECT 1 FROM UserAccount us WHERE us.id = :userAccountId) ")
    Set<String> findActiveTokensBySpecificUserAccount(UUID userAccountId);

    void deleteAllByUserAccountId(UUID userAccountId);

    @Query("SELECT DISTINCT dt.token FROM PushNotificationDeviceToken dt WHERE dt.active = TRUE AND EXISTS (SELECT 1 FROM Administrator adm WHERE adm.customerId = :customerId AND adm.status = ACTIVE)")
    Set<String> findActiveTokensByCustomerIdAdministrators(UUID customerId);

    @Modifying
    @Transactional
    @Query("DELETE FROM PushNotificationDeviceToken t WHERE t.active = false AND t.deactivatedAt < :threshold")
    int deleteDeactivatedBefore(@Param("threshold") Instant threshold);

    @Modifying
    @Transactional
    @Query("DELETE FROM PushNotificationDeviceToken t WHERE t.active = true AND t.lastRegisteredAt < :threshold")
    int deleteStaleBefore(@Param("threshold") Instant threshold);
}


/*
* notificações a se fazer:
* - alunos embarcados
* - notificações por viagem específica (embarcados) e apenas vinculados
* -
* */