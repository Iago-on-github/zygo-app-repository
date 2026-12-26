package com.travel_system.backend_app.exceptions.catchException;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.exceptions.standardError.AccessRestrictedError;
import com.travel_system.backend_app.exceptions.standardError.BusinessRuleError;
import com.travel_system.backend_app.exceptions.standardError.StandardError;
import com.travel_system.backend_app.exceptions.standardError.ValidationError;
import com.travel_system.backend_app.service.CustomerTimeService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.messaging.handler.annotation.support.MethodArgumentTypeMismatchException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@ControllerAdvice
public class CapturedAndCustomizedExceptions {

    private static final Logger log = LoggerFactory.getLogger(CapturedAndCustomizedExceptions.class);

    private final CustomerTimeService customerTimeService;

    public CapturedAndCustomizedExceptions(CustomerTimeService customerTimeService) {
        this.customerTimeService = customerTimeService;
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(InvalidJwtAuthenticationToken.class)
    public final ResponseEntity<StandardError> invalidJwtAuthenticationException(InvalidJwtAuthenticationToken ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(EmailNotVerifiedException.class)
    public final ResponseEntity<StandardError> EmailNotVerifiedException(EmailNotVerifiedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(NotAuthorizedException.class)
    public final ResponseEntity<StandardError> NotAuthorizedException(NotAuthorizedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(CustomerMismatchException.class)
    public final ResponseEntity<StandardError> CustomerMismatchException(CustomerMismatchException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(ReauthenticationRequiredException.class)
    public final ResponseEntity<StandardError> ReauthenticationRequiredException(ReauthenticationRequiredException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(EmptyMandatoryFieldsFoundException.class)
    public final ResponseEntity<StandardError> emptyMandatoryFieldsException(EmptyMandatoryFieldsFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InvalidRecoveryCodeException.class)
    public final ResponseEntity<StandardError> InvalidRecoveryCodeException(InvalidRecoveryCodeException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(CustomerInactiveException.class)
    public final ResponseEntity<StandardError> CustomerInactiveException(CustomerInactiveException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InvalidResetTokenException.class)
    public final ResponseEntity<StandardError> InvalidResetTokenException(InvalidResetTokenException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DocumentProcessingException.class)
    public final ResponseEntity<StandardError> DocumentProcessingException(DocumentProcessingException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(AccountAnonymizedException.class)
    public final ResponseEntity<StandardError> AccountAnonymizedException(AccountAnonymizedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(ImageProcessingException.class)
    public final ResponseEntity<StandardError> ImageProcessingException(ImageProcessingException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MinorStudentNotAllowedException.class)
    public final ResponseEntity<StandardError> MinorStudentNotAllowedException(MinorStudentNotAllowedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InactiveVehicleException.class)
    public final ResponseEntity<StandardError> InactiveVehicleException(InactiveVehicleException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(NoSuchCoordinates.class)
    public final ResponseEntity<StandardError> noSuchCoordinatesException(NoSuchCoordinates ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DomainValidationException.class)
    public final ResponseEntity<StandardError> DomainValidationException(DomainValidationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(TripEntryLimitExceededException.class)
    public final ResponseEntity<StandardError> TripEntryLimitExceededException(TripEntryLimitExceededException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(ErrorWithEmailProcessVerificationException.class)
    public final ResponseEntity<StandardError> ErrorWithEmailProcessVerificationException(ErrorWithEmailProcessVerificationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(TripNotFoundException.class)
    public final ResponseEntity<StandardError> tripNotFoundException(TripNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(RegistrationPhotoNotFoundException.class)
    public final ResponseEntity<StandardError> RegistrationPhotoNotFoundException(RegistrationPhotoNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(TransportRegistrationNotFoundException.class)
    public final ResponseEntity<StandardError> TransportRegistrationNotFoundException(TransportRegistrationNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(DocumentNotFoundException.class)
    public final ResponseEntity<StandardError> DocumentNotFoundException(DocumentNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CnhNotFoundException.class)
    public final ResponseEntity<StandardError> CnhNotFoundException(CnhNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(InstitutionNotFoundException.class)
    public final ResponseEntity<StandardError> InstitutionNotFoundException(InstitutionNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(VehicleNotFoundException.class)
    public final ResponseEntity<StandardError> VehicleNotFoundException(VehicleNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(TravelException.class)
    public final ResponseEntity<StandardError> travelException(TravelException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(CustomerTermAbsencePeriodException.class)
    public final ResponseEntity<StandardError> CustomerTermAbsencePeriodException(CustomerTermAbsencePeriodException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationNotUnderReviewException.class)
    public final ResponseEntity<StandardError> RegistrationNotUnderReviewException(RegistrationNotUnderReviewException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationStatusNotCompatible.class)
    public final ResponseEntity<StandardError> RegistrationStatusNotCompatible(RegistrationStatusNotCompatible ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationRequestNotCancelableException.class)
    public final ResponseEntity<StandardError> RegistrationRequestNotCancelableException(RegistrationRequestNotCancelableException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationNotRenewableException.class)
    public final ResponseEntity<StandardError> RegistrationNotRenewableException(RegistrationNotRenewableException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationNotUpdatableException.class)
    public final ResponseEntity<StandardError> RegistrationNotUpdatableException(RegistrationNotUpdatableException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(HasTransportRegistrationException.class)
    public final ResponseEntity<StandardError> HasTransportRegistrationException(HasTransportRegistrationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(OutdatedConsentTermException.class)
    public final ResponseEntity<StandardError> OutdatedConsentTermException(OutdatedConsentTermException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(HealthDeclarationAlreadyExistsException.class)
    public final ResponseEntity<StandardError> HealthDeclarationAlreadyExistsException(HealthDeclarationAlreadyExistsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(DocumentConflictException.class)
    public final ResponseEntity<StandardError> DocumentConflictException(DocumentConflictException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(HasAlreadyHolidayDateException.class)
    public final ResponseEntity<StandardError> HasAlreadyHolidayDateException(HasAlreadyHolidayDateException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(CourseAlreadyExistsException.class)
    public final ResponseEntity<StandardError> CourseAlreadyExistsException(CourseAlreadyExistsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(ResourceInUseException.class)
    public final ResponseEntity<StandardError> ResourceInUseException(ResourceInUseException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(ScheduledTripAlreadyExistsException.class)
    public final ResponseEntity<StandardError> ScheduledTripAlreadyExistsException(ScheduledTripAlreadyExistsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(EmailAlreadyVerifiedException.class)
    public final ResponseEntity<StandardError> EmailAlreadyVerifiedException(EmailAlreadyVerifiedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(StudentAlreadyHasResponsibleAdultException.class)
    public final ResponseEntity<StandardError> StudentAlreadyHasResponsibleAdultException(StudentAlreadyHasResponsibleAdultException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(InvitationExpiredException.class)
    public final ResponseEntity<StandardError> InvitationExpiredException(InvitationExpiredException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(UserAlreadyHasProfileException.class)
    public final ResponseEntity<StandardError> UserAlreadyHasProfileException(UserAlreadyHasProfileException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(InvitationRoleMismatchException.class)
    public final ResponseEntity<StandardError> InvitationRoleMismatchException(InvitationRoleMismatchException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(MinorStudentResponsibleAdultTransferRequiredException.class)
    public final ResponseEntity<StandardError> MinorStudentResponsibleAdultTransferRequiredException(MinorStudentResponsibleAdultTransferRequiredException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(ResponsibleAdultStudentLimitExceededException.class)
    public final ResponseEntity<StandardError> ResponsibleAdultStudentLimitExceededException(ResponsibleAdultStudentLimitExceededException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(BootstrapAlreadyCompletedException.class)
    public final ResponseEntity<StandardError> BootstrapAlreadyCompletedException(BootstrapAlreadyCompletedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    @ExceptionHandler(FileTooLargeException.class)
    public final ResponseEntity<StandardError> FileTooLargeException(FileTooLargeException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    @ExceptionHandler(RecalculateEtaException.class)
    public final ResponseEntity<StandardError> recalculateEtaException(RecalculateEtaException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_GATEWAY);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(LiveLocationDataNotFoundException.class)
    public final ResponseEntity<StandardError> LiveLocationDataNotFoundException(LiveLocationDataNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(RegistrationNotFoundException.class)
    public final ResponseEntity<StandardError> RegistrationNotFoundException(RegistrationNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CustomerHolidayNotFoundException.class)
    public final ResponseEntity<StandardError> CustomerHolidayNotFoundException(CustomerHolidayNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CourseNotFoundException.class)
    public final ResponseEntity<StandardError> CourseNotFoundException(CourseNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(PayloadNotFoundException.class)
    public final ResponseEntity<StandardError> PayloadNotFoundException(PayloadNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(ResponsibleAdultHasNoStudentsException.class)
    public final ResponseEntity<StandardError> ResponsibleAdultHasNoStudentsException(ResponsibleAdultHasNoStudentsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(TravelStudentAssociationNotFoundException.class)
    public final ResponseEntity<StandardError> TravelStudentAssociationNotFoundException(TravelStudentAssociationNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(InvitationNotFoundException.class)
    public final ResponseEntity<StandardError> InvitationNotFoundException(InvitationNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(BoardingAlreadyConfirmedException.class)
    public final ResponseEntity<StandardError> BoardingAlreadyConfirmedException(BoardingAlreadyConfirmedException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(CustomerNotificationLogicException.class)
    public final ResponseEntity<StandardError> CustomerNotificationLogicException(CustomerNotificationLogicException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(SensitiveOperationException.class)
    public final ResponseEntity<StandardError> SensitiveOperationException(SensitiveOperationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InvitationNotPendingException.class)
    public final ResponseEntity<StandardError> InvitationNotPendingException(InvitationNotPendingException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(TravelDirectionRequiredException.class)
    public final ResponseEntity<StandardError> TravelDirectionRequiredException(TravelDirectionRequiredException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InvalidInvitationProcessException.class)
    public final ResponseEntity<StandardError> InvalidInvitationProcessException(InvalidInvitationProcessException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(TravelPeriodRequiredException.class)
    public final ResponseEntity<StandardError> TravelPeriodRequiredException(TravelPeriodRequiredException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InactiveDriverException.class)
    public final ResponseEntity<StandardError> InactiveDriverException(InactiveDriverException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(StudentAlreadyLinkedToTrip.class)
    public final ResponseEntity<StandardError> StudentAlreadyLinkedToTrip(StudentAlreadyLinkedToTrip ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(RegistrationRequestNotEditableException.class)
    public final ResponseEntity<StandardError> RegistrationRequestNotEditableException(RegistrationRequestNotEditableException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(HasAlreadyTermDataExistsException.class)
    public final ResponseEntity<StandardError> HasAlreadyTermDataExistsException(HasAlreadyTermDataExistsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    @ExceptionHandler(ConstraintViolationException.class)
    public final ResponseEntity<StandardError> ConstraintViolationException(ConstraintViolationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    @ExceptionHandler(DocumentValidationException.class)
    public final ResponseEntity<StandardError> DocumentValidationException(DocumentValidationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    @ExceptionHandler(InfectedFileException.class)
    public final ResponseEntity<StandardError> InfectedFileException(InfectedFileException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    @ExceptionHandler(UserNotInvitableException.class)
    public final ResponseEntity<StandardError> UserNotInvitableException(UserNotInvitableException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(InvalidTravelDirectionException.class)
    public final ResponseEntity<StandardError> InvalidTravelDirectionException(InvalidTravelDirectionException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(DuplicatePendingInvitationException.class)
    public final ResponseEntity<StandardError> DuplicatePendingInvitation(DuplicatePendingInvitationException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(ProfileAlreadyExistsInCustomer.class)
    public final ResponseEntity<StandardError> ProfileAlreadyExistsInCustomer(ProfileAlreadyExistsInCustomer ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(InactiveAccountException.class)
    public final ResponseEntity<StandardError> InactiveAccountException(InactiveAccountException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(StandardRouteException.class)
    public final ResponseEntity<StandardError> StandardRouteException(StandardRouteException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    @ExceptionHandler(EntityLimitExceededException.class)
    public final ResponseEntity<StandardError> EntityLimitExceededException(EntityLimitExceededException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @ResponseStatus(HttpStatus.GONE)
    @ExceptionHandler(ResourceGoneException.class)
    public final ResponseEntity<StandardError> ResourceGoneException(ResourceGoneException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.GONE);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public final ResponseEntity<StandardError> MethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(RegistrationIncompleteException.class)
    public final ResponseEntity<StandardError> RegistrationIncompleteException(RegistrationIncompleteException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(EntityNotFoundException.class)
    public final ResponseEntity<StandardError> EntityNotFoundException (EntityNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(ConditionsNotFoundException.class)
    public final ResponseEntity<StandardError> ConditionsNotFoundException (ConditionsNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CustomerNotFoundException.class)
    public final ResponseEntity<StandardError> CustomerNotFoundException (CustomerNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CustomerTermNotFoundException.class)
    public final ResponseEntity<StandardError> CustomerTermNotFoundException (CustomerTermNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CityNotFoundException.class)
    public final ResponseEntity<StandardError> CityNotFoundException (CityNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(ProfilePictureNotFoundException.class)
    public final ResponseEntity<StandardError> ProfilePictureNotFoundException (ProfilePictureNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(StudentNotAssociatedWithResponsibleAdultException.class)
    public final ResponseEntity<StandardError> StudentNotAssociatedWithResponsibleAdultException (StudentNotAssociatedWithResponsibleAdultException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }


    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DuplicateResourceException.class)
    public final ResponseEntity<StandardError> DuplicateResourceException (DuplicateResourceException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(HealthConsentRequiredException.class)
    public final ResponseEntity<StandardError> HealthConsentRequiredException (HealthConsentRequiredException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(CannotTransferStudentToSameResponsibleAdultException.class)
    public final ResponseEntity<StandardError> CannotTransferStudentToSameResponsibleAdultException (CannotTransferStudentToSameResponsibleAdultException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(InactiveAccountModificationException.class)
    public final ResponseEntity<StandardError> InactiveAccountModificationException (InactiveAccountModificationException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(IllegalStateException.class)
    public final ResponseEntity<StandardError> IllegalStateException (IllegalStateException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(IllegalArgumentException.class)
    public final ResponseEntity<StandardError> IllegalArgumentException (IllegalArgumentException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(PermissionNotFoundException.class)
    public final ResponseEntity<StandardError> PermissionNotFoundException (PermissionNotFoundException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(UnderageResponsibleAdultException.class)
    public final ResponseEntity<StandardError> UnderageResponsibleAdultException (UnderageResponsibleAdultException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.PRECONDITION_REQUIRED)
    @ExceptionHandler(StepUpRequiredException.class)
    public final ResponseEntity<StandardError> StepUpRequiredException (StepUpRequiredException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.PRECONDITION_REQUIRED);
    }

    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ExceptionHandler(InvalidBootstrapSecretException.class)
    public final ResponseEntity<StandardError> InvalidBootstrapSecretException (InvalidBootstrapSecretException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNAUTHORIZED);
    }

    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ExceptionHandler(InvalidRefreshTokenException.class)
    public final ResponseEntity<StandardError> InvalidRefreshTokenException(InvalidRefreshTokenException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNAUTHORIZED);
    }

    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    @ExceptionHandler(RateLimitExceededException .class)
    public final ResponseEntity<StandardError> RateLimitExceededException  (RateLimitExceededException   ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.TOO_MANY_REQUESTS);
    }

    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    @ExceptionHandler(RecoveryRateLimitedException .class)
    public final ResponseEntity<StandardError> RecoveryRateLimitedException  (RecoveryRateLimitedException   ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.TOO_MANY_REQUESTS);
    }

    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(RedisConnectionFailureException.class)
    public final ResponseEntity<StandardError> RedisConnectionFailureException (RedisConnectionFailureException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(SensitiveOperationInternalError.class)
    public final ResponseEntity<StandardError> SensitiveOperationInternalError (SensitiveOperationInternalError  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    @ExceptionHandler(RateLimitServiceUnavailableException .class)
    public final ResponseEntity<StandardError> RateLimitServiceUnavailableException  (RateLimitServiceUnavailableException   ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    @ExceptionHandler(AntivirusUnavailableException .class)
    public final ResponseEntity<StandardError> AntivirusUnavailableException (AntivirusUnavailableException   ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    @ExceptionHandler(StorageException.class)
    public final ResponseEntity<StandardError> StorageException (StorageException  ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(AccessRestrictedException.class)
    public final ResponseEntity<AccessRestrictedError> AccessRestrictedException(AccessRestrictedException ex, WebRequest webRequest) {
        AccessRestrictedError accessRestricted = new AccessRestrictedError(
                customerTimeService.instant(),
                HttpStatus.FORBIDDEN.value(),
                ex.getMessage(),
                webRequest.getDescription(false),
                "ACCESS_RESTRICTED",
                ex.getAccessCategory(),
                ex.getRestrictionLevel(),
                ex.getRestrictions()
        );

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(accessRestricted);
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(BusinessRuleException.class)
    public final ResponseEntity<StandardError> BusinessRuleException(BusinessRuleException ex, WebRequest webRequest) {
        BusinessRuleError businessRuleError = new BusinessRuleError(
                customerTimeService.instant(),
                HttpStatus.FORBIDDEN.value(),
                ex.getMessage(),
                webRequest.getDescription(false),
                ex.getErrorCode(),
                ex.getDetails()
        );

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(businessRuleError);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(StudentNotLinkedToTripException.class)
    public final ResponseEntity<StandardError> StudentNotLinkedToTripException(StudentNotLinkedToTripException ex, WebRequest webRequest) {
        // a mensagem original contém o e-mail do estudante
        return buildErrorResponse("Estudante não está ativo em nenhuma viagem", webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(EntityAssignmentNotFoundException.class)
    public final ResponseEntity<StandardError> EntityAssignmentNotFoundException(EntityAssignmentNotFoundException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.NOT_FOUND);
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(EtaDataStatesInvalidException.class)
    public final ResponseEntity<StandardError> EtaDataStatesInvalidException(EtaDataStatesInvalidException ex, WebRequest webRequest) {
        // a mensagem original contém dados internos do cache
        log.warn("Dados de ETA inválidos", ex);
        return buildErrorResponse("Dados de previsão de chegada da viagem inválidos ou indisponíveis", webRequest, HttpStatus.CONFLICT);
    }

    // falhas de @Valid no corpo da requisição
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public final ResponseEntity<StandardError> MethodArgumentNotValidException(MethodArgumentNotValidException ex, WebRequest webRequest) {
        Map<String, String> fields = new LinkedHashMap<>();

        for (ObjectError error : ex.getBindingResult().getAllErrors()) {
            String name = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            String message = error.getDefaultMessage() != null ? error.getDefaultMessage() : "valor inválido";
            fields.merge(name, message, (first, second) -> first + "; " + second);
        }

        ValidationError validationError = new ValidationError(
                customerTimeService.instant(),
                HttpStatus.BAD_REQUEST.value(),
                "Existem campos inválidos na requisição",
                webRequest.getDescription(false),
                fields
        );

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(validationError);
    }

    // JSON malformado, corpo ausente ou valor incompatível com o tipo do campo (data, enum, UUID...)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public final ResponseEntity<StandardError> HttpMessageNotReadableException(HttpMessageNotReadableException ex, WebRequest webRequest) {
        String message = "Corpo da requisição ausente ou malformado";

        if (ex.getCause() instanceof JsonMappingException mappingException) {
            String field = mappingException.getPath().stream()
                    .map(JsonMappingException.Reference::getFieldName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("."));

            if (!field.isEmpty()) message = "Valor ou formato inválido no campo: " + field;
        }

        return buildErrorResponse(message, webRequest, HttpStatus.BAD_REQUEST);
    }

    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ExceptionHandler(BadCredentialsException.class)
    public final ResponseEntity<StandardError> BadCredentialsException(BadCredentialsException ex, WebRequest webRequest) {
        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.UNAUTHORIZED);
    }

    // falha interna durante o login (ex: banco indisponível), com mensagem genérica para não expor detalhes
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(InternalAuthenticationServiceException.class)
    public final ResponseEntity<StandardError> InternalAuthenticationServiceException(InternalAuthenticationServiceException ex, WebRequest webRequest) {
        log.error("Falha interna ao autenticar", ex);
        return buildErrorResponse("Não foi possível realizar o login no momento. Tente novamente mais tarde", webRequest, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // sem usuário autenticado (ex: token expirado) mantém 401, para o front conseguir renovar a sessão
    @ExceptionHandler(AccessDeniedException.class)
    public final ResponseEntity<StandardError> AccessDeniedException(AccessDeniedException ex, WebRequest webRequest) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return buildErrorResponse("Autenticação necessária ou sessão expirada", webRequest, HttpStatus.UNAUTHORIZED);
        }

        return buildErrorCustomerResponse(ex, webRequest, HttpStatus.FORBIDDEN);
    }

    // mensagem genérica para não expor detalhes do SQL
    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(DataIntegrityViolationException.class)
    public final ResponseEntity<StandardError> DataIntegrityViolationException(DataIntegrityViolationException ex, WebRequest webRequest) {
        log.error("Violação de integridade no banco de dados", ex);
        return buildErrorResponse("Operação não permitida: os dados informados conflitam com registros existentes ou estão incompletos", webRequest, HttpStatus.CONFLICT);
    }

    private ResponseEntity<StandardError> buildErrorCustomerResponse(Exception ex, WebRequest webRequest, HttpStatus httpStatus) {
        return buildErrorResponse(ex.getMessage(), webRequest, httpStatus);
    }

    private ResponseEntity<StandardError> buildErrorResponse(String message, WebRequest webRequest, HttpStatus httpStatus) {
        StandardError standardError = new StandardError(
                customerTimeService.instant(),
                httpStatus.value(),
                message,
                webRequest.getDescription(false)
        );

        return ResponseEntity.status(httpStatus).body(standardError);
    }

}
