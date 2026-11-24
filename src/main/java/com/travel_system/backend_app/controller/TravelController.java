package com.travel_system.backend_app.controller;

import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.model.dtos.TravelPreviewDTO;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.*;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.StudentTravelStatus;
import com.travel_system.backend_app.service.TravelService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/v1/travel")
@RequireAccess(AccessCategory.TRANSPORT_OPERATIONS)
public class TravelController {

    private final TravelService travelService;

    public TravelController(TravelService travelService) {
        this.travelService = travelService;
    }

    @PostMapping("/create")
    public ResponseEntity<TravelResponseDTO> createTravel(@RequestBody TravelRequestDTO travelRequestDTO, UriComponentsBuilder componentsBuilder) {
        TravelResponseDTO responseDTO = travelService.createTravel(travelRequestDTO);

        URI uri = componentsBuilder.path("/{id}").buildAndExpand(responseDTO.id()).toUri();

        return ResponseEntity.created(uri).body(responseDTO);
    }

    @PostMapping("/start")
    public ResponseEntity<Void> startMyTravel() {
        travelService.startMyTravel();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/schedule")
    public ResponseEntity<TravelScheduleResponseDTO> scheduledTrip(@Valid @RequestBody ScheduledTravelRequestDTO dto, UriComponentsBuilder componentsBuilder) {
        TravelScheduleResponseDTO responseDTO = travelService.scheduledTrip(dto);

        URI uri = componentsBuilder.path("/{id}").buildAndExpand(responseDTO.id()).toUri();

        return ResponseEntity.created(uri).body(responseDTO);
    }

    @PostMapping("/{travelId}/end")
    public ResponseEntity<Void> endTravel(@PathVariable UUID travelId) {
        travelService.endTravel(travelId);
        return ResponseEntity.noContent().build();
    }

    @RequireAccess(AccessCategory.TRAVEL_BOARDING)
    @PostMapping("/{travelId}/join")
    public ResponseEntity<JoinTravelResponseDTO> joinTravel(@PathVariable UUID travelId, Authentication authentication) {
        String studentEmail = authentication.getName(); // email do student logado

        return ResponseEntity.ok().body(travelService.joinTravel(travelId, studentEmail, StudentTravelStatus.ACTIVE));
    }

    @PutMapping("/{travelId}/change/{driverId}")
    public ResponseEntity<Void> driverChange(@PathVariable UUID travelId, @PathVariable UUID driverId) {
        travelService.driverChanged(travelId, driverId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/cancel")
    public ResponseEntity<CancelTravelResponseDTO> cancelTravel(CancelTravelDTO dto) {
        return ResponseEntity.ok().body(travelService.cancelTravel(dto));
    }

    @RequireAccess(AccessCategory.IN_PROGRESS)
    @PostMapping("/{travelId}/leave")
    public ResponseEntity<Void> leaveTravel (@PathVariable UUID travelId, Authentication authentication) {
        String studentEmail = authentication.getName(); // email do student logado

        travelService.leaveTravel(travelId, studentEmail, StudentTravelStatus.LEFT);
        return ResponseEntity.noContent().build();
    }

    @RequireAccess(AccessCategory.IN_PROGRESS)
    @GetMapping("/activeTrips")
    public ResponseEntity<ActiveStudentTravelDTO> getActiveTravelByStudent(Authentication auth) {
        String studentEmail = auth.getName();

        return ResponseEntity.ok().body(travelService.getActiveTravelByStudent(studentEmail));
    }

    @GetMapping("/{travelId}/preview")
    public ResponseEntity<TravelPreviewDTO> getTravelPreview(@PathVariable UUID travelId) {
        return ResponseEntity.ok().body(travelService.getTravelPreview(travelId));
    }

    @GetMapping("/{travelId}/standard")
    public ResponseEntity<StandardRouteResponseDTO> getTravelStandardRoute(@PathVariable UUID travelId) {
        return ResponseEntity.ok().body(travelService.getTravelStandardRoute(travelId));
    }
}
