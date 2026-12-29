package com.travel_system.backend_app.controller.develop;

import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.jobs.CustomerJobs;
import com.travel_system.backend_app.jobs.InactivityAccountJobs;
import com.travel_system.backend_app.jobs.MinorStudentJobs;
import com.travel_system.backend_app.model.dtos.mapboxApi.RouteDetailsDTO;
import com.travel_system.backend_app.model.dtos.mapboxApi.RouteDeviationDTO;
import com.travel_system.backend_app.model.dtos.mensageria.StudentProximityNotificationMessage;
import com.travel_system.backend_app.model.dtos.notifications.SystemPushNotificationCommandDTO;
import com.travel_system.backend_app.model.dtos.request.RouteDeviationRequestDTO;
import com.travel_system.backend_app.model.dtos.request.VehicleLocationRequestDTO;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.Priority;
import com.travel_system.backend_app.model.enums.SystemNotificationAudience;
import com.travel_system.backend_app.service.*;
import com.travel_system.backend_app.utils.FirebaseNotificationSender;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserUUID;

@RestController
@RequestMapping("/api/private-test")
@Profile("dev")
@RequireAccess(AccessCategory.BACKEND_SYSTEM)
public class DevSandboxController {
    // testes de fluxos e endpoints que não devem/precisam ser expostos ao público

    private final TravelTrackingService travelTrackingService;
    private final RouteCalculationService routeCalculationService;
    private final MapboxAPIService mapboxAPIService;
    private final PushNotificationService pushNotificationService;
    private final FirebaseNotificationSender firebaseNotificationSender;

    private final InactivityAccountJobs inactivityAccountJobs;
    private final MinorStudentJobs minorStudentJobs;
    private final CustomerJobs customerJobs;

    public DevSandboxController(TravelTrackingService travelTrackingService, RouteCalculationService routeCalculationService, MapboxAPIService mapboxAPIService, PushNotificationService pushNotificationService, FirebaseNotificationSender firebaseNotificationSender, InactivityAccountJobs inactivityAccountJobs, MinorStudentJobs minorStudentJobs, CustomerJobs customerJobs) {
        this.travelTrackingService = travelTrackingService;
        this.routeCalculationService = routeCalculationService;
        this.mapboxAPIService = mapboxAPIService;
        this.pushNotificationService = pushNotificationService;
        this.firebaseNotificationSender = firebaseNotificationSender;
        this.inactivityAccountJobs = inactivityAccountJobs;
        this.minorStudentJobs = minorStudentJobs;
        this.customerJobs = customerJobs;
    }

    @GetMapping("/{travelId}/location")
    public ResponseEntity<Void> processNewLocation(@PathVariable UUID travelId, @RequestBody VehicleLocationRequestDTO vehicleLocationRequest) {
        travelTrackingService.processNewLocation(vehicleLocationRequest);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/deviation")
    public ResponseEntity<RouteDeviationDTO> isRouteDeviation(@RequestBody RouteDeviationRequestDTO routeDeviationRequestDTO) {
        RouteDeviationDTO deviationDTO = routeCalculationService.isRouteDeviation(routeDeviationRequestDTO);
        return ResponseEntity.ok().body(deviationDTO);
    }

    @GetMapping("/calculate")
    public ResponseEntity<RouteDetailsDTO> calculateRoute(
            @RequestParam double originLong,
            @RequestParam double originLat,
            @RequestParam double destLong,
            @RequestParam double destLat) {
        return ResponseEntity.ok().body(mapboxAPIService.calculateRoute(originLong, originLat, destLong, destLat, List.of()));
    }

    @PostMapping("/{travelId}")
    public ResponseEntity<Void> processVehicleMovement(@PathVariable UUID travelId, @RequestBody VehicleLocationRequestDTO vehicleLocationRequest) {
        pushNotificationService.processVehicleMovement(vehicleLocationRequest);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/inactivity/run")
    public ResponseEntity<Void> runInactivityJob() {
        inactivityAccountJobs.inactiveAccountJobs();

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/send-push/{userAccountId}")
    public ResponseEntity<Void> sendFirebasePush(@PathVariable UUID userAccountId) {
        SystemPushNotificationCommandDTO systemPushNotificationCommandDTO = new SystemPushNotificationCommandDTO(
                SystemNotificationAudience.SPECIFIC_USER_ACCOUNT,
                null,
                null,
                null,
                null,
                userAccountId,
                "Notifcação para teste",
                "Envio de teste de notificação para o próprio user",
                "link de teste",
                Priority.NORMAL,
                Map.of());

        firebaseNotificationSender.sendSystemNotification(systemPushNotificationCommandDTO);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/responsible-reminder/run")
    public ResponseEntity<Void> runRequireResponsibleReminderJob() {
        minorStudentJobs.sendRequireResponsibleReminder();

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/unlink-users")
    public ResponseEntity<Void> runUnlinkUsersFromCustomer() {
        customerJobs.unlinkUsersFromCustomer();

        return ResponseEntity.ok().build();
    }
}
