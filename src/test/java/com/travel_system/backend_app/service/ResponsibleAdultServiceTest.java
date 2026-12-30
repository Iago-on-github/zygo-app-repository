package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.ResponsibleAdultRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.ResponsibleAdultResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultProfileDTO;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.AddressResponseDTO;
import com.travel_system.backend_app.model.dtos.response.ResponsibleAdultResponseDTO;
import com.travel_system.backend_app.model.dtos.response.StudentResponsibleAdultDTO;
import com.travel_system.backend_app.model.enums.CitySize;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.ResponsibleAdultType;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.StudentRelationshipType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResponsibleAdultServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();
        responsibleEmail = "responsible@gmail.com";

        // configura auth
        Authentication auth = new UsernamePasswordAuthenticationToken(responsibleEmail, null, List.of(new SimpleGrantedAuthority("ROLE_RESPONSIBLE")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        // configura tenant
        TenantContext.setCurrentTenant(customerId);

        // responsável
        responsibleAccount = new UserAccount(
                UUID.randomUUID(),
                responsibleEmail,
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.RESPONSIBLE_ADULT,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS)
        );

        Address responsibleAddress = new Address(
                UUID.randomUUID(),
                "Rua Barão de Cotegipe",
                412,
                "Centro",
                "Feira de Santana",
                "44002-000",
                "Casa 01"
        );

        responsibleAdult = new ResponsibleAdult(
                UUID.randomUUID(),
                responsibleAccount,
                "Mariana",
                "Almeida",
                "52998224725",
                "+5575998877665",
                responsibleAddress,
                ResponsibleAdultType.LEGAL_RESPONSIBLE,
                null,
                LocalDate.of(1982, 7, 9),
                GeneralStatus.ACTIVE,
                Instant.now().minus(20, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null
        );
        responsibleAdult.assignCustomer(customerId);

        // estudante (menor de idade, vinculado ao responsável)
        UserAccount studentAccount = new UserAccount(
                UUID.randomUUID(),
                "student@email.com",
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.STUDENT,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS)
        );

        Address studentAddress = new Address(
                UUID.randomUUID(),
                "Rua Barão de Cotegipe",
                412,
                "Centro",
                "Feira de Santana",
                "44002-000",
                "Casa 01"
        );

        student = new Student(
                UUID.randomUUID(),
                studentAccount,
                "Lucas",
                "Almeida",
                "+5575991122334",
                studentAddress,
                "39053344705",
                null,
                LocalDate.now().minusYears(14),
                GeneralStatus.ACTIVE,
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                StudentRelationshipType.PARENT
        );
        student.setStudentShift(new HashSet<>(Set.of(Shift.MORNING)));
        student.assignCustomer(customerId);

        responsibleAdult.addStudent(student);

        // customer (tenant atual)
        City city = new City(
                LocalDate.now().minusDays(120),
                LocalDate.now().minusDays(400),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Feira de Santana",
                UUID.randomUUID()
        );

        Address customerAddress = new Address(
                UUID.randomUUID(),
                "Avenida Maria Quitéria",
                2100,
                "Kalilândia",
                "Feira de Santana",
                "44001-344",
                "Bloco B"
        );

        customer = new Customer(
                customerId,
                "Transporte Escolar Sertão",
                "transporte-escolar-sertao",
                "Transporte Escolar Sertão LTDA",
                "45723174000110",
                "contato@transportesertao.com",
                "+5575932104567",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PRIVATE_CLIENT,
                null,
                customerAddress,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(90),
                30,
                30,
                7,
                CustomerPlan.PRO,
                Set.of(Shift.MORNING, Shift.AFTERNOON),
                Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                "America/Sao_Paulo",
                true,
                Instant.now().minus(400, ChronoUnit.DAYS),
                Instant.now().minus(2, ChronoUnit.DAYS)
        );

        // dtos auxiliares
        AddressResponseDTO responsibleAddressResponseDTO = new AddressResponseDTO(
                responsibleAddress.getId(),
                "Rua Barão de Cotegipe",
                412,
                "Centro",
                "Feira de Santana",
                "44002-000",
                "Casa 01"
        );

        StudentResponsibleAdultDTO studentResponsibleAdultDTO = new StudentResponsibleAdultDTO(
                student.getId(),
                StudentRelationshipType.PARENT
        );

        responsibleAdultResponseDTO = new ResponsibleAdultResponseDTO(
                responsibleAdult.getId(),
                responsibleEmail,
                "Mariana",
                "Almeida",
                "52998224725",
                "+5575998877665",
                responsibleAddressResponseDTO,
                Set.of(studentResponsibleAdultDTO),
                ResponsibleAdultType.LEGAL_RESPONSIBLE,
                null,
                LocalDate.of(1982, 7, 9),
                GeneralStatus.ACTIVE,
                customerId,
                responsibleAdult.getCreatedAt(),
                responsibleAdult.getUpdatedAt()
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.removeCurrentTenant();
    }

    @InjectMocks
    private ResponsibleAdultService responsibleAdultService;

    @Mock
    private ResponsibleAdultRepository responsibleAdultRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private StudentRepository studentRepository;

    @Mock
    private UserAccountService userAccountService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private CustomerTimeService customerTimeService;

    @Mock
    private ResponsibleAdultRequestMapper responsibleAdultRequestMapper;
    @Mock
    private ResponsibleAdultResponseMapper responsibleAdultResponseMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private UserAccount responsibleAccount;
    private ResponsibleAdult responsibleAdult;
    private Student student;
    private Customer customer;

    private ResponsibleAdultResponseDTO responsibleAdultResponseDTO;

    private String responsibleEmail;

    private ArgumentCaptor<ResponsibleAdult> responsibleArgCaptor = ArgumentCaptor.forClass(ResponsibleAdult.class);
    private ArgumentCaptor<Student> studentArgCaptor = ArgumentCaptor.forClass(Student.class);

    @Nested
    class getAllResponsibleAdults {
        PageRequest pageable;
        PageImpl<ResponsibleAdult> mockPage;

        @BeforeEach
        void setUp() {
            pageable = PageRequest.of(0, 15);
            mockPage = new PageImpl<>(List.of(responsibleAdult), pageable, 20);
        }

        @Test
        void shouldReturnMappedResponsibleAdultsPageWhenTenantIsSet() {
            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    any(),
                    any(),
                    any(),
                    eq(pageable)))
                    .thenReturn(mockPage);
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            Page<ResponsibleAdultResponseDTO> result = responsibleAdultService.getAllResponsibleAdults(responsibleEmail, null, null, null, pageable);

            // page
            assertEquals(responsibleAdultResponseDTO, result.getContent().getFirst());
            assertEquals(1, result.getContent().size());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("Deve realizar a normalização do email antes de enviar para o repository")
        void shouldTrimAndLowercaseEmailBeforeQuerying() {
            String unformattedEmail = " UNformatTED@gmail.com ";
            String formattedEmail = "unformatted@gmail.com";

            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(formattedEmail),
                    any(),
                    any(),
                    any(),
                    eq(pageable)))
                    .thenReturn(mockPage);
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            responsibleAdultService.getAllResponsibleAdults(unformattedEmail, null, null, null, pageable);

            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(formattedEmail),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldConvertBlankFiltersToNull() {
            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    any(),
                    any(),
                    any(),
                    eq(pageable)))
                    .thenReturn(mockPage);
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            responsibleAdultService.getAllResponsibleAdults(responsibleEmail, " ", " ", " ", pageable);

            // os campos name, lastName e neighborhood inseridos como blank devem ser null
            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldTrimFilterValues() {
            String expectedTrimName = "joão";
            String expectedTrimLastName = "cancelo";
            String expectedTrimNeighborhood = "Center";

            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    eq(expectedTrimName),
                    eq(expectedTrimLastName),
                    eq(expectedTrimNeighborhood),
                    eq(pageable)))
                    .thenReturn(mockPage);
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            responsibleAdultService.getAllResponsibleAdults(responsibleEmail, " joão ", " cancelo ", "Center  ", pageable);

            // os campos name, lastName e neighborhood inseridos como com espaços devem ter sido limpos pelo trim
            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    eq(expectedTrimName),
                    eq(expectedTrimLastName),
                    eq(expectedTrimNeighborhood),
                    eq(pageable)
            );

            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldIgnoreSortAndKeepPageNumberAndSize() {
            PageRequest sortedPageable = PageRequest.of(2, 10, Sort.by(Sort.Direction.DESC, "name"));
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    any(),
                    any(),
                    any(),
                    any(Pageable.class)))
                    .thenReturn(mockPage);
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            responsibleAdultService.getAllResponsibleAdults(responsibleEmail, null, null, null, sortedPageable);

            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    isNull(),
                    isNull(),
                    isNull(),
                    pageableCaptor.capture()
            );

            // o sort enviado pelo cliente deve ser descartado, mantendo apenas página e tamanho
            Pageable usedPageable = pageableCaptor.getValue();
            assertEquals(2, usedPageable.getPageNumber());
            assertEquals(10, usedPageable.getPageSize());
            assertTrue(usedPageable.getSort().isUnsorted());
        }

        @Test
        void shouldReturnEmptyPageWhenNoResponsibleAdultsMatch() {
            PageImpl<ResponsibleAdult> emptyPage = new PageImpl<>(List.of(), pageable, 0);

            when(responsibleAdultRepository.findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    any(),
                    any(),
                    any(),
                    eq(pageable)))
                    .thenReturn(emptyPage);

            Page<ResponsibleAdultResponseDTO> result = responsibleAdultService.getAllResponsibleAdults(responsibleEmail, "inexistente", null, null, pageable);

            assertTrue(result.isEmpty());
            assertEquals(0, result.getTotalElements());

            verify(responsibleAdultRepository, times(1)).findAllByOptionalParameters(
                    eq(getCurrentTenant()),
                    eq(responsibleEmail),
                    eq("inexistente"),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            // sem resultados, o mapper não deve ser chamado
            verify(responsibleAdultResponseMapper, never()).toDTO(any());
        }

        @Test
        void shouldThrowIllegalStateExceptionWhenTenantIsNull() {
            TenantContext.removeCurrentTenant();

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> responsibleAdultService.getAllResponsibleAdults(null, null, null, null, null));

            assertEquals("Usuário sem Customer vinculado", ex.getMessage());

            verifyNoInteractions(responsibleAdultRepository, responsibleAdultResponseMapper);
        }
    }

    @Nested
    class getResponsibleAdultById {

        @Test
        void shouldReturnResponsibleAdultWhenIdExists() {
            when(responsibleAdultRepository.findById(responsibleAdult.getId())).thenReturn(Optional.of(responsibleAdult));
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            ResponsibleAdultResponseDTO result = responsibleAdultService.getResponsibleAdultById(responsibleAdult.getId());
            
            assertEquals(responsibleAdult.getId(), result.id());
            
            verify(responsibleAdultRepository, times(1)).findById(eq(responsibleAdult.getId()));
            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultDoesNotExist() {
            when(responsibleAdultRepository.findById(responsibleAdult.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.getResponsibleAdultById(responsibleAdult.getId()));

            assertEquals("Entidade ResponsibleAdult não encontrada pelo Id: " + responsibleAdult.getId(), ex.getMessage());

            verifyNoMoreInteractions(responsibleAdultRepository);

            verifyNoInteractions(responsibleAdultResponseMapper);
        }
    }

    @Nested
    class getResponsibleAdultByCpf {

        @Test
        void shouldReturnResponsibleAdultWhenCpfIsFormatted() {
            CpfSearchRequestDTO cpfSearchRequestDTO = new CpfSearchRequestDTO("52998224725");

            when(responsibleAdultRepository.findByCpf(cpfSearchRequestDTO.cpf())).thenReturn(Optional.of(responsibleAdult));
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            ResponsibleAdultResponseDTO result = responsibleAdultService.getResponsibleAdultByCpf(new CpfSearchRequestDTO("529.982.247-25"));
            
            assertEquals(responsibleAdult.getCpf(), result.cpf());
            
            verify(responsibleAdultRepository, times(1)).findByCpf(eq(cpfSearchRequestDTO.cpf()));
            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldReturnResponsibleAdultWhenCpfHasOnlyDigits() {
            String onlyDigitsCpf = "52998224725";
            CpfSearchRequestDTO cpfSearchRequestDTO = new CpfSearchRequestDTO(onlyDigitsCpf);

            when(responsibleAdultRepository.findByCpf(onlyDigitsCpf)).thenReturn(Optional.of(responsibleAdult));
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            ResponsibleAdultResponseDTO result = responsibleAdultService.getResponsibleAdultByCpf(cpfSearchRequestDTO);

            assertEquals(responsibleAdultResponseDTO, result);
            assertEquals(onlyDigitsCpf, result.cpf());

            // cpf já sem máscara deve ser repassado ao repository sem alterações
            verify(responsibleAdultRepository, times(1)).findByCpf(eq(onlyDigitsCpf));
            verify(responsibleAdultResponseMapper, times(1)).toDTO(responsibleAdult);
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenCpfNotFound() {
            when(responsibleAdultRepository.findByCpf(any())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.getResponsibleAdultByCpf(new CpfSearchRequestDTO("553.111.222-99")));

            assertEquals("Usuário não encontrado.", ex.getMessage());

            verifyNoMoreInteractions(responsibleAdultRepository);
            verifyNoInteractions(responsibleAdultResponseMapper);
        }
    }

    @Nested
    class getResponsibleAdultByStudentId {

        @Test
        void shouldReturnResponsibleAdultWhenStudentHasOne() {  
            when(responsibleAdultRepository.findByStudentsId(student.getId())).thenReturn(Optional.of(responsibleAdult));
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            ResponsibleAdultResponseDTO result = responsibleAdultService.getResponsibleAdultByStudentId(student.getId());
            
            // verifica se foi o mesmo responsável que retornou
            assertEquals(student.getResponsibleAdult().getId(), result.id());
            
            verify(responsibleAdultRepository, times(1)).findByStudentsId(eq(student.getId()));
            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenStudentHasNoResponsibleAdult() {
            when(responsibleAdultRepository.findByStudentsId(student.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.getResponsibleAdultByStudentId(student.getId()));

            assertEquals("Entidade ResponsibleAdult não encontrada pelo Id do estudante: " + student.getId(), ex.getMessage());

            verifyNoMoreInteractions(responsibleAdultRepository);
            verifyNoInteractions(responsibleAdultResponseMapper);
        }
    }
    
    @Nested
    class getStudentsByResponsibleAdult {

        @Test
        void shouldReturnStudentsLinkedToResponsibleAdult() {
            StudentResponsibleAdultDTO linkedStudent = new StudentResponsibleAdultDTO(student.getId(), StudentRelationshipType.PARENT);
            StudentResponsibleAdultDTO anotherLinkedStudent = new StudentResponsibleAdultDTO(UUID.randomUUID(), StudentRelationshipType.UNCLE);

            when(responsibleAdultRepository.findStudentsById(responsibleAdult.getId())).thenReturn(Set.of(linkedStudent, anotherLinkedStudent));

            Set<StudentResponsibleAdultDTO> result = responsibleAdultService.getStudentsByResponsibleAdult(responsibleAdult.getId());

            assertEquals(2, result.size());
            assertTrue(result.contains(linkedStudent));
            assertTrue(result.contains(anotherLinkedStudent));

            verify(responsibleAdultRepository, times(1)).findStudentsById(eq(responsibleAdult.getId()));
            verifyNoInteractions(responsibleAdultResponseMapper);
        }

        @Test
        void shouldReturnEmptySetWhenResponsibleAdultHasNoStudents() {
            when(responsibleAdultRepository.findStudentsById(responsibleAdult.getId())).thenReturn(new HashSet<>());

            Set<StudentResponsibleAdultDTO> result = responsibleAdultService.getStudentsByResponsibleAdult(responsibleAdult.getId());

            assertNotNull(result);
            assertTrue(result.isEmpty());

            verify(responsibleAdultRepository, times(1)).findStudentsById(eq(responsibleAdult.getId()));
            verifyNoInteractions(responsibleAdultResponseMapper);
        }
    }
    
    @Nested
    class getCurrentResponsibleAdult {

        @Test
        void shouldReturnCurrentResponsibleAdultWhenAuthenticated() {
            when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
            when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

            ResponsibleAdultResponseDTO result = responsibleAdultService.getCurrentResponsibleAdult();
            
            assertEquals(responsibleEmail, result.email());
            
            verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));
            verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFoundForEmail() {
            when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.getCurrentResponsibleAdult());
            
            assertEquals("Nenhum Responsável encontrado pelo Email: " + responsibleEmail, ex.getMessage());
            
            verifyNoMoreInteractions(responsibleAdultRepository);
            
            verifyNoInteractions(responsibleAdultResponseMapper);
            
        }

        @Test
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            // remove auth
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> responsibleAdultService.getCurrentResponsibleAdult());

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(responsibleAdultRepository, responsibleAdultResponseMapper);
        }
    }

    @Nested
    class createForExistingAccount {
        ResponsibleAdultProfileDTO profileDTO;

        @BeforeEach
        void setUp() {
            AddressRequestDTO addressRequestDTO = new AddressRequestDTO(
                    "Rua Barão de Cotegipe",
                    412,
                    "Centro",
                    "Feira de Santana",
                    "44002000",
                    "Casa 01"
            );

            ResponsibleAdultInvitationDTO invitationDTO = new ResponsibleAdultInvitationDTO(
                    ResponsibleAdultType.LEGAL_RESPONSIBLE
            );

            ResponsibleAdultAcceptDTO acceptDTO = new ResponsibleAdultAcceptDTO(
                    "Mariana",
                    "Almeida",
                    "52998224725",
                    "+5575998877665",
                    LocalDate.of(1982, 7, 9),
                    addressRequestDTO
            );

            profileDTO = new ResponsibleAdultProfileDTO(invitationDTO, acceptDTO);
        }

        @Nested
        class successCases {

            @Test
            void shouldCreateResponsibleAdultWhenDataIsValid() {
                when(responsibleAdultRequestMapper.toEntity(profileDTO)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertNotNull(savedValue);

                assertEquals("+5575998877665", savedValue.getTelephone());
                assertEquals("52998224725", savedValue.getCpf());
                assertEquals(responsibleAccount.getId(), savedValue.getUserAccount().getId());
                assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());
                assertEquals(getCurrentTenant(), savedValue.getCustomerId());

                verify(responsibleAdultRequestMapper, times(1)).toEntity(eq(profileDTO));

                verify(responsibleAdultRepository, times(1)).existsByUserAccountIdIgnoringTenant(eq(responsibleAccount.getId()));
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575998877665"));
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq("52998224725"));

            }

            @Test
            void shouldNormalizeTelephoneBeforeCheckingDuplicityAndSaving() {
                ResponsibleAdultAcceptDTO accept = new ResponsibleAdultAcceptDTO(
                        null,
                        null,
                        null,
                        "(75) 9 9887-7665",
                        LocalDate.of(1982, 7,9),
                        null
                );

                profileDTO = new ResponsibleAdultProfileDTO(null, accept);

                when(responsibleAdultRequestMapper.toEntity(profileDTO)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();
                
                assertEquals("+5575998877665", savedValue.getTelephone());
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575998877665"));

            }

            @Test
            void shouldNormalizeCpfBeforeCheckingDuplicityAndSaving() {
                ResponsibleAdultAcceptDTO accept = new ResponsibleAdultAcceptDTO(
                        null,
                        null,
                        "888.333.111-21",
                        null,
                        LocalDate.of(1982, 7, 9),
                        null
                );

                profileDTO = new ResponsibleAdultProfileDTO(null, accept);

                when(responsibleAdultRequestMapper.toEntity(profileDTO)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals("88833311121", savedValue.getCpf());
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq("88833311121"));

            }

            @Test
            @DisplayName("deve realiazr a criação do responsável quando ele completa 18 anos hoje")
            void shouldCreateResponsibleAdultWhenTurns18Today() {
                ResponsibleAdultAcceptDTO acceptDTO = new ResponsibleAdultAcceptDTO(
                        null,
                        null,
                        null,
                        null,
                        LocalDate.now().minusYears(18),
                        null
                );

                profileDTO = new ResponsibleAdultProfileDTO(null, acceptDTO);

                when(responsibleAdultRequestMapper.toEntity(profileDTO)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertNotNull(savedValue);

                // confirma maior de idade
                assertTrue(Period.between(savedValue.getBirthdate(), LocalDate.now()).getYears() >= 18);

                verify(responsibleAdultRequestMapper, times(1)).toEntity(eq(profileDTO));

/*                verify(responsibleAdultRepository, times(1)).existsByUserAccountIdIgnoringTenant(eq(responsibleAccount.getId()));
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575998877665"));
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq("52998224725"));*/

            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldThrowDuplicateResourceExceptionWhenUserAccountAlreadyHasResponsibleProfile() {
                when(responsibleAdultRepository.existsByUserAccountIdIgnoringTenant(responsibleAccount.getId())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO));
                
                assertEquals("Esse user já existe no sistema como um responsável", ex.getMessage());
                
                verifyNoMoreInteractions(responsibleAdultRepository);
                
                verify(responsibleAdultRepository, never()).save(any());
            
                verifyNoInteractions(responsibleAdultRequestMapper, customerTimeService);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyExists() {
                when(responsibleAdultRepository.existsByUserAccountIdIgnoringTenant(responsibleAccount.getId())).thenReturn(false);
                when(responsibleAdultRepository.existsByTelephoneIgnoringTenant("+5575998877665")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO));

                assertEquals("O telefone informado já está em uso por outro usuário no sistema.", ex.getMessage());

                verify(responsibleAdultRepository, times(1)).existsByUserAccountIdIgnoringTenant(eq(responsibleAccount.getId()));
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575998877665"));

                // fluxo interrompido antes da checagem de cpf e do save
                verify(responsibleAdultRepository, never()).existsByCpfIgnoringTenant(any());
                verify(responsibleAdultRepository, never()).save(any());
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(responsibleAdultRequestMapper, customerTimeService);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenCpfAlreadyExists() {
                when(responsibleAdultRepository.existsByUserAccountIdIgnoringTenant(responsibleAccount.getId())).thenReturn(false);
                when(responsibleAdultRepository.existsByTelephoneIgnoringTenant("+5575998877665")).thenReturn(false);
                when(responsibleAdultRepository.existsByCpfIgnoringTenant("52998224725")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO));

                assertEquals("O Cpf informado já está em uso no sistema", ex.getMessage());

                verify(responsibleAdultRepository, times(1)).existsByUserAccountIdIgnoringTenant(eq(responsibleAccount.getId()));
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575998877665"));
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq("52998224725"));

                // fluxo interrompido antes da validação de idade e do save
                verify(responsibleAdultRepository, never()).save(any());
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(responsibleAdultRequestMapper, customerTimeService);
            }

            @Test
            void shouldThrowUnderageResponsibleAdultExceptionWhenUnder18() {
                ResponsibleAdultAcceptDTO acceptDTO = new ResponsibleAdultAcceptDTO(
                        null,
                        null,
                        null,
                        null,
                        LocalDate.now().minusYears(17),
                        null
                );

                profileDTO = new ResponsibleAdultProfileDTO(null, acceptDTO);

                when(customerTimeService.today()).thenReturn(LocalDate.now());

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO));

                assertEquals("O responsável deve ter 18 anos ou mais", ex.getMessage());

                verifyNoInteractions(responsibleAdultRequestMapper);

                verify(responsibleAdultRepository, never()).save(any());
            }

            @Test
            void shouldThrowUnderageResponsibleAdultExceptionWhenTurns18Tomorrow() {
                ResponsibleAdultAcceptDTO acceptDTO = new ResponsibleAdultAcceptDTO(
                        null,
                        null,
                        null,
                        null,
                        LocalDate.now().minusYears(18).plusDays(1),
                        null
                );

                profileDTO = new ResponsibleAdultProfileDTO(null, acceptDTO);

                when(customerTimeService.today()).thenReturn(LocalDate.now());

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> responsibleAdultService.createForExistingAccount(responsibleAccount, getCurrentTenant(), profileDTO));

                assertEquals("O responsável deve ter 18 anos ou mais", ex.getMessage());

                verifyNoInteractions(responsibleAdultRequestMapper);

                verify(responsibleAdultRepository, never()).save(any());
            }
        }
    }

    @Nested
    class updateResponsibleAdult {
        ResponsibleAdultUpdateDTO responsibleAdultUpdateDTO;

        @BeforeEach
        void setUp() {
            AddressUpdateDTO addressUpdateDTO = new AddressUpdateDTO(
                    "Avenida Getúlio Vargas",
                    1500,
                    "Kalilândia",
                    "Feira de Santana",
                    "44025010",
                    "Apto 302"
            );

            responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                    "mariana.nova@gmail.com",
                    "novaSenha123",
                    "Marina",
                    "Souza",
                    "11144477735",
                    "75991234567",
                    ResponsibleAdultType.EMERGENCY_CONTACT,
                    LocalDate.of(1985, 3, 22),
                    addressUpdateDTO
            );
        }

        @Nested
        class successCases {

            @Test
            void shouldUpdateResponsibleAdultWhenDataIsValid() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(passwordEncoder.encode(responsibleAdultUpdateDTO.password())).thenReturn("66323%%hsdasdasdas");
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals("mariana.nova@gmail.com", savedValue.getUserAccount().getEmail());
                assertEquals("11144477735", savedValue.getCpf());
                assertEquals("+5575991234567", savedValue.getTelephone());

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
                verify(passwordEncoder, times(1)).encode(eq("novaSenha123"));
                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));
                verify(userAccountService, times(1)).changePassword(responsibleAccount, "66323%%hsdasdasdas");
            }

            @Test
            void shouldLowercaseAndUpdateEmailWhenNewEmailIsNotRegistered() {
                String unformattedEmail = "marianA.Nova@gmail.com";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        unformattedEmail,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDate.of(1985, 3, 22),
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(userAccountRepository.existsByEmail("mariana.nova@gmail.com")).thenReturn(false);
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals("mariana.nova@gmail.com", savedValue.getUserAccount().getEmail());

                verify(userAccountRepository, times(1)).existsByEmail(eq("mariana.nova@gmail.com"));

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());

            }

            @Test
            void shouldNotCheckEmailDuplicityWhenEmailDiffersOnlyByCase() {
                // mesmo email atual (responsible@gmail.com), apenas com letras maiúsculas
                String sameEmailDifferentCase = "RESPONSIBLE@Gmail.com";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        sameEmailDifferentCase,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // email continua o mesmo, normalizado em minúsculas
                assertEquals(responsibleEmail, savedValue.getUserAccount().getEmail());

                // após normalizar, o email é igual ao atual, então não deve checar duplicidade
                verifyNoInteractions(userAccountRepository);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            private static Stream<Arguments> blankAndNullFieldProvider() {
                return Stream.of(
                        Arguments.of((String) null),
                        Arguments.of(" ")
                );
            }

            @ParameterizedTest
            @MethodSource("blankAndNullFieldProvider")
            void shouldKeepCurrentEmailWhenEmailIsNullOrBlank(String invalidEmail) {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        invalidEmail,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // email continua o mesmo, normalizado em minúsculas
                assertEquals(responsibleEmail, savedValue.getUserAccount().getEmail());

                // não deve checar duplicidade
                verifyNoInteractions(userAccountRepository);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldNormalizeAndUpdateCpfWhenNotRegistered() {
                String formattedCpf = "111.444.777-35";
                String normalizedCpf = "11144477735";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        formattedCpf,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRepository.existsByCpfIgnoringTenant(normalizedCpf)).thenReturn(false);
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // cpf salvo sem máscara
                assertEquals(normalizedCpf, savedValue.getCpf());

                // a checagem de duplicidade deve usar o cpf já normalizado
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq(normalizedCpf));

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldNotCheckCpfDuplicityWhenNormalizedCpfIsSameAsCurrent() {
                String normalizedCpf = responsibleAdult.getCpf();

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        normalizedCpf,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // cpf não deve ter mudado
                assertEquals(normalizedCpf, savedValue.getCpf());

                // a checagem nunca acontece
                verify(responsibleAdultRepository, never()).existsByCpfIgnoringTenant(any());

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @ParameterizedTest
            @MethodSource("blankAndNullFieldProvider")
            void shouldSkipCpfUpdateWhenCpfIsNullOrBlank(String cpf) {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        cpf,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // cpf não deve ser null ou vazio
                assertNotNull(savedValue.getCpf());
                assertFalse(savedValue.getCpf().isBlank());

                // a checagem nunca acontece
                verify(responsibleAdultRepository, never()).existsByCpfIgnoringTenant(any());

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldNormalizeAndUpdateTelephoneWhenNotRegistered() {
                String formattedTelephone = "(75) 9 9123-4567";
                String normalizedTelephone = "+5575991234567";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        formattedTelephone,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // telefone salvo e normalizado
                assertEquals(normalizedTelephone, savedValue.getTelephone());

                // a checagem de duplicidade deve usar o telefone já normalizado
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldNotCheckTelephoneDuplicityWhenNormalizedTelephoneIsSameAsCurrent() {
                String currentTelephone = responsibleAdult.getTelephone();
                String formattedCurrentTelephone = "(75) 9 9887-7665";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        formattedCurrentTelephone,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // telefone não deve ter mudado
                assertEquals(currentTelephone, savedValue.getTelephone());

                // após normalizar, o telefone é igual ao atual, então a checagem nunca acontece
                verify(responsibleAdultRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @ParameterizedTest
            @MethodSource("blankAndNullFieldProvider")
            void shouldSkipTelephoneUpdateWhenTelephoneIsNullOrBlank(String telephone) {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        telephone,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // telefone não deve ser null ou vazio
                assertNotNull(savedValue.getTelephone());
                assertFalse(savedValue.getTelephone().isBlank());

                verify(responsibleAdultRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve aceitar a mudança da data de nascimento quando a data de nascimento nova for de 18 anos exatamente hoje")
            void shouldAcceptBirthdateChangeWhenTurns18Today() {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDate.now().minusYears(18),
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                ResponsibleAdultResponseDTO result = responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // confirma os 18 anos hoje
                assertEquals(18, Period.between(LocalDate.now().minusYears(18), LocalDate.now()).getYears());
                
                // a mudança da data em si é responsabilidade do mapstruct

                verifyNoInteractions(userAccountRepository);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldSkipAgeValidationWhenBirthdateIsNull() {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
//                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // confirma que a data não foi modificada
                assertNotNull(savedValue.getBirthdate());

                verifyNoInteractions(userAccountRepository);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @Test
            void shouldEncodeAndPassToUpdatePasswordWhenPasswordIsProvided() {
                String encodedPass = "ahisdha%%3222dasd";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        "my-password-123@",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
//                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(passwordEncoder.encode(responsibleAdultUpdateDTO.password())).thenReturn(encodedPass);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                verifyNoInteractions(userAccountRepository);

                verify(passwordEncoder, times(1)).encode(eq("my-password-123@"));
                verify(userAccountService, times(1)).changePassword(responsibleAccount, encodedPass);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }

            @ParameterizedTest
            @MethodSource("blankAndNullFieldProvider")
            void shouldNotChangePasswordWhenPasswordIsNullOrBlank(String password) {
                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        password,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRequestMapper.toUpdate(responsibleAdultUpdateDTO, responsibleAdult)).thenReturn(responsibleAdult);
//                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);
                when(responsibleAdultResponseMapper.toDTO(responsibleAdult)).thenReturn(responsibleAdultResponseDTO);

                responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // confirma que a senha não foi modificada
                assertNotNull(savedValue.getUserAccount().getPassword());

                verifyNoInteractions(userAccountRepository);

                verifyNoInteractions(passwordEncoder);

                verify(responsibleAdultResponseMapper, times(1)).toDTO(any());
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(userAccountRepository, responsibleAdultRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));
                
                assertEquals("Entidade ResponsibleAdult não encontrada pelo email: " + responsibleEmail, ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);
                
                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowInactiveAccountModificationExceptionWhenAccountIsInactive() {
                responsibleAdult.setStatus(GeneralStatus.INACTIVE);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));

                InactiveAccountModificationException exception = assertThrows(InactiveAccountModificationException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));
                
                assertEquals("Sua conta está inativa, não é possível prosseguir", exception.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);
                
                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenEmailAlreadyRegistered() {
                // email do dto do setup (mariana.nova@gmail.com) já pertence a outro usuário
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(userAccountRepository.existsByEmail("mariana.nova@gmail.com")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("Já existe um usuário cadastrado com esse email.", ex.getMessage());

                // email atual não deve ter sido alterado
                assertEquals(responsibleEmail, responsibleAdult.getUserAccount().getEmail());

                verify(userAccountRepository, times(1)).existsByEmail(eq("mariana.nova@gmail.com"));

                // fluxo interrompido antes das checagens de cpf/telefone e do save
                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenCpfAlreadyRegistered() {
                String newCpf = "11144477735";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        newCpf,
                        null,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRepository.existsByCpfIgnoringTenant(newCpf)).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("Já existe um usuário cadastrado com esse cpf", ex.getMessage());

                // cpf atual não deve ter sido alterado
                assertEquals("52998224725", responsibleAdult.getCpf());

                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));
                verify(responsibleAdultRepository, times(1)).existsByCpfIgnoringTenant(eq(newCpf));

                // fluxo interrompido antes da checagem de telefone e do save
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyRegistered() {
                String newTelephone = "75991234567";
                String normalizedTelephone = "+5575991234567";

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        newTelephone,
                        null,
                        null,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("Já existe um usuário cadastrado com o telefone informado", ex.getMessage());

                // telefone atual não deve ter sido alterado
                assertEquals("+5575998877665", responsibleAdult.getTelephone());

                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));
                verify(responsibleAdultRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                // fluxo interrompido antes da validação de idade e do save
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder, customerTimeService);
            }

            @Test
            void shouldThrowUnderageResponsibleAdultExceptionWhenNewBirthdateIsUnder18() {
                LocalDate today = LocalDate.now();
                LocalDate underageBirthdate = today.minusYears(15);

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        underageBirthdate,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(today);

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("O responsável deve ter 18 anos ou mais", ex.getMessage());

                // data de nascimento atual não deve ter sido alterada
                assertEquals(LocalDate.of(1982, 7, 9), responsibleAdult.getBirthdate());

                verify(customerTimeService, times(1)).today();
                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));

                // fluxo interrompido antes do mapper e do save
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder);
            }

            @Test
            void shouldThrowUnderageResponsibleAdultExceptionWhenNewBirthdateTurns18Tomorrow() {
                LocalDate today = LocalDate.now();
                // completa 18 anos amanhã, ou seja, hoje ainda tem 17
                LocalDate turns18TomorrowBirthdate = today.minusYears(18).plusDays(1);

                responsibleAdultUpdateDTO = new ResponsibleAdultUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        turns18TomorrowBirthdate,
                        null
                );

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(today);

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> responsibleAdultService.updateResponsibleAdult(responsibleAdultUpdateDTO));

                assertEquals("O responsável deve ter 18 anos ou mais", ex.getMessage());

                // confirma que ainda falta 1 dia para os 18 anos
                assertEquals(17, Period.between(turns18TomorrowBirthdate, today).getYears());

                // data de nascimento atual não deve ter sido alterada
                assertEquals(LocalDate.of(1982, 7, 9), responsibleAdult.getBirthdate());

                verify(customerTimeService, times(1)).today();
                verify(responsibleAdultRepository, times(1)).findByEmail(eq(responsibleEmail));

                // fluxo interrompido antes do mapper e do save
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(userAccountRepository, responsibleAdultRequestMapper, responsibleAdultResponseMapper, passwordEncoder);
            }
        }
    }

    @Nested
    class updateResponsibleAdultStatus {

        @Nested
        class successCases {

            @Test
            void shouldDeactivateWhenHasNoStudents() {
                responsibleAdult.removeStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());

                verifyNoInteractions(customerRepository, customerTimeService);
            }

            @Test
            void shouldDeactivateWhenHasOnlyAdultStudents() {
                student.setBirthdate(LocalDate.now().minusYears(20)); // estudante com 20y
                responsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());

                verifyNoInteractions(customerRepository);
            }

            @Test
            @DisplayName("deve desativar o responsável quando o estudante faz 18 anos hoje")
            void shouldDeactivateWhenStudentTurns18Today() {
                student.setBirthdate(LocalDate.now().minusYears(18)); // estudante com 18y
                responsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());

                verifyNoInteractions(customerRepository);
            }

            @Test
            @DisplayName("deve desativar o responsável com menores quando o customer não requer um vínculo com responsável")
            void shouldDeactivateWithMinorStudentsWhenCustomerDoesNotRequireResponsible() {
                student.setBirthdate(LocalDate.now().minusYears(17)); // estudante menor
                responsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(false);
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());
            }

            @Test
            @DisplayName("deve ativar o responsável com estudantes menores quando o customer requerer o vínculo com responsável")
            void shouldActivateWithMinorStudentsEvenWhenCustomerRequiresResponsible() {
                student.setBirthdate(LocalDate.now().minusYears(17)); // estudante menor
                responsibleAdult.addStudent(student);
                responsibleAdult.setStatus(GeneralStatus.INACTIVE);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.ACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());

                verify(customerRepository, never()).findRequireResponsibleForMinorById(any());
            }

            private static Stream<Arguments> studentAgeProvider() {
                return Stream.of(
                        Arguments.of(LocalDate.now().minusYears(17)),
                        Arguments.of(LocalDate.now().minusYears(20))
                );
            }

            @ParameterizedTest
            @MethodSource("studentAgeProvider")
            @DisplayName("deve manter os estudantes linkados ao responsáveis ao realizar a desativação")
            void shouldKeepStudentLinksWhenDeactivating(LocalDate studentAge) {
                student.setBirthdate(studentAge); // ajusta a idade do estudante para menor e maior, respectivamente
                responsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.save(responsibleAdult)).thenReturn(responsibleAdult);

                responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE));

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());
                assertEquals(student, savedValue.getStudents().stream().findFirst().get());
            }
        }
        
        @Nested
        class failureCases {

            @ParameterizedTest
            @EnumSource(GeneralStatus.class)
            void shouldThrowDuplicateResourceExceptionWhenStatusIsAlreadyTheSame(GeneralStatus status) {
                responsibleAdult.setStatus(status);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(status)));

                assertEquals("ResponsibleAdult já está com o status de " + status, ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar exception quando o responsável tentar desativar, mas tem menores vinculados e o customer requer o vínculo")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenDeactivatingWithMinorAndCustomerRequires() {
                student.setBirthdate(LocalDate.now().minusYears(17)); // estudante menor
                responsibleAdult.addStudent(student);

                String expectedErrMsg = "Você possui ao menos um estudante menor de idade vinculado e o espaço exige o vínculo obrigatório de menores com responsáveis. " +
                        "Para prosseguir, será necessário realizar o desvínculo com o menor através do processo de transferência de responsável.";

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(MinorStudentResponsibleAdultTransferRequiredException.class, () -> responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);
                
                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(eq(getCurrentTenant()));
            }

            @Test
            @DisplayName("deve lançar exception ao desativar quando o estudante faz 18 anos amanhã e o customer requer o vínculo")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenStudentTurns18Tomorrow() {
                LocalDate today = LocalDate.now();
                student.setBirthdate(today.minusYears(18).plusDays(1)); // faz 18 anos amanhã -> ainda menor hoje
                responsibleAdult.addStudent(student);

                String expectedErrMsg = "Você possui ao menos um estudante menor de idade vinculado e o espaço exige o vínculo obrigatório de menores com responsáveis. " +
                        "Para prosseguir, será necessário realizar o desvínculo com o menor através do processo de transferência de responsável.";

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(customerTimeService.today()).thenReturn(today);
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(MinorStudentResponsibleAdultTransferRequiredException.class,
                        () -> responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

                assertEquals(expectedErrMsg, ex.getMessage());

                verify(responsibleAdultRepository, never()).save(any());
                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(getCurrentTenant());
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                        () -> responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

                assertEquals("Entidade ResponsibleAdult não encontrada pelo email: " + responsibleEmail, ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(customerRepository, customerTimeService);
            }

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class,
                        () -> responsibleAdultService.updateResponsibleAdultStatus(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(responsibleAdultRepository, customerRepository, customerTimeService);
            }
        }
    }

    @Nested
    class addStudentsToResponsibleAdult {
        StudentResponsibleAdultDTO dto;

        @BeforeEach
        void setUp() {
            responsibleAdult.removeStudent(student);
            student.setWithoutResponsibleSince(LocalDate.now().minusDays(13));

            dto = new StudentResponsibleAdultDTO(student.getId(), StudentRelationshipType.PARENT);
        }

        @Nested
        class successCases {

            @Test
            void shouldLinkStudentWhenAllRulesAreSatisfied() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.addStudentsToResponsibleAdult(dto);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                assertFalse(savedValue.getStudents().isEmpty());
                assertEquals(
                        StudentRelationshipType.PARENT,
                        savedValue.getStudents().stream().findFirst().map(Student::getStudentRelationshipType).get()
                );
                assertNotNull(student.getResponsibleAdult());

                assertNull(student.getWithoutResponsibleSince());

                verify(eventPublisher, times(1)).publishEvent(eq(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId())));

            }

            @Test
            @DisplayName("deve limpar o campo 'withoutResponsibleSice' do estudante quando vínculo acontecer")
            void shouldClearWithoutResponsibleSinceWhenLinking() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.addStudentsToResponsibleAdult(dto);

                assertNull(student.getWithoutResponsibleSince(), "O withoutResponsibleSice precisa ser null");
                
                verify(responsibleAdultRepository, times(1)).save(any());
            }

            @Test
            @DisplayName("deve realizar o vinculo quando o responsável em questão tiver apenas um slot disponível até chegar ao limite")
            void shouldLinkWhenResponsibleAdultHasOneSlotLeft() {
                int maxStudentPerResponsible = customer.getPlan().getMaxStudentsPerResponsible();

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn((long) maxStudentPerResponsible - 1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.addStudentsToResponsibleAdult(dto);

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // quantidade de estudantes p/ o responsável deve ser igual ao limite permitido agora
                assertEquals(maxStudentPerResponsible, savedValue.getStudents().size());

                assertFalse(savedValue.getStudents().isEmpty());
                assertEquals(
                        StudentRelationshipType.PARENT,
                        savedValue.getStudents().stream().findFirst().map(Student::getStudentRelationshipType).get()
                );
                assertNotNull(student.getResponsibleAdult());
                assertNull(student.getWithoutResponsibleSince());

                verify(eventPublisher, times(1)).publishEvent(eq(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId())));
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class,
                        () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(responsibleAdultRepository, studentRepository, customerRepository, eventPublisher);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("Entidade ResponsibleAdult não encontrada pelo email: " + responsibleEmail, ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService, studentRepository);
            }

            @Test
            void shouldThrowInactiveAccountExceptionWhenResponsibleAdultIsInactive() {
                responsibleAdult.setStatus(GeneralStatus.INACTIVE);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));
                
                assertEquals("O responsável autenticado está desativado no sistema", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService, studentRepository);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("Estudante não encontrado pelo ID: " + student.getId(), ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("Deve lançar exception quando o customer do responsável e do estudante forem diferentes")
            void shouldThrowCustomerMismatchExceptionWhenCustomersDiffer() {
                ResponsibleAdult responsibleWithDifferentCustomer = new ResponsibleAdult(
                        UUID.randomUUID(),
                        responsibleAccount,
                        "Mariana",
                        "Almeida",
                        "52998224725",
                        "+5575998877665",
                        null,
                        ResponsibleAdultType.LEGAL_RESPONSIBLE,
                        null,
                        LocalDate.of(1982, 7, 9),
                        GeneralStatus.ACTIVE,
                        Instant.now().minus(20, ChronoUnit.DAYS),
                        Instant.now().minus(1, ChronoUnit.DAYS),
                        null
                );
                responsibleWithDifferentCustomer.assignCustomer(UUID.randomUUID());

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleWithDifferentCustomer));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));

                CustomerMismatchException ex = assertThrows(CustomerMismatchException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("Divergência entre customer identificada entre as entidades.", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            void shouldThrowIllegalStateExceptionWhenStudentHasNoBirthdate() {
                student.setBirthdate(null);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("O estudante não possui data de nascimento cadastrada", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            void shouldThrowInactiveAccountExceptionWhenStudentIsInactive() {
                student.setStatus(GeneralStatus.INACTIVE);  

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("O estudante informado está desativado no sistema", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante já possuir vínculo com um responsável")
            void shouldThrowStudentAlreadyHasResponsibleAdultExceptionWhenStudentAlreadyLinked() {
                responsibleAdult.addStudent(student);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));

                StudentAlreadyHasResponsibleAdultException ex = assertThrows(StudentAlreadyHasResponsibleAdultException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("O estudante ja possui um responsável vínculado", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar exception quando o limite máximo de vínculos de responsáveis com diferentes estudantes chegar (count = limit)")
            void shouldThrowResponsibleAdultStudentLimitExceededExceptionWhenLimitIsReached() {
                int limit = customer.getPlan().getMaxStudentsPerResponsible();

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn((long) limit);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                ResponsibleAdultStudentLimitExceededException ex = assertThrows(ResponsibleAdultStudentLimitExceededException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("O responsável atingiu a quantidade máxima permitida de estudantes", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, customerRepository);

                verifyNoInteractions(eventPublisher, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar exception quando o limite máximo de vínculos de responsáveis com diferentes estudantes for excedido (count = limit + 1)")
            void shouldThrowResponsibleAdultStudentLimitExceededExceptionWhenCountExceedsLimit() {
                int exceedsLimit = customer.getPlan().getMaxStudentsPerResponsible() + 1;

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn((long) exceedsLimit);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                ResponsibleAdultStudentLimitExceededException ex = assertThrows(ResponsibleAdultStudentLimitExceededException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("O responsável atingiu a quantidade máxima permitida de estudantes", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, customerRepository);

                verifyNoInteractions(eventPublisher, customerTimeService);
            }

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(studentRepository.countByResponsibleAdultId(responsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> responsibleAdultService.addStudentsToResponsibleAdult(dto));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, customerRepository);

                verifyNoInteractions(eventPublisher, customerTimeService);
            }
        }
    }

    @Nested
    class transferStudentToAnotherResponsible {
        ResponsibleAdult newResponsibleAdult;
        TransferStudentToAnotherResponsibleDTO dto;

        @BeforeEach
        void setUp() {
            newResponsibleAdult = new ResponsibleAdult(
                    UUID.randomUUID(),
                    responsibleAccount,
                    "newResponsible",
                    "for transfer",
                    "33998224725",
                    "+5592998877665",
                    null,
                    ResponsibleAdultType.LEGAL_RESPONSIBLE,
                    null,
                    LocalDate.of(1982, 7, 9),
                    GeneralStatus.ACTIVE,
                    Instant.now().minus(20, ChronoUnit.DAYS),
                    Instant.now().minus(1, ChronoUnit.DAYS),
                    null
            );
            newResponsibleAdult.assignCustomer(customer.getId());

            dto = new TransferStudentToAnotherResponsibleDTO(newResponsibleAdult.getId(), ResponsibleAdultType.LEGAL_RESPONSIBLE, StudentRelationshipType.PARENT);
        }

        @Nested
        class successCases {

            @Test
            void shouldTransferMinorStudentToNewResponsibleAdult() {
                dto = new TransferStudentToAnotherResponsibleDTO(newResponsibleAdult.getId(), ResponsibleAdultType.EMERGENCY_CONTACT, StudentRelationshipType.GRANDPARENT);
                student.setWithoutResponsibleSince(LocalDate.now().minusDays(10));

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(dto.newResponsibleAdultId())).thenReturn(Optional.of(newResponsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId());

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedStudentValue = studentArgCaptor.getValue();

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedNewResponsibleValue = responsibleArgCaptor.getValue();

                // deve ter removido do responsável atual
                assertTrue(responsibleAdult.getStudents().isEmpty());

                // no novo, deve realizar o vínculo
                assertEquals(newResponsibleAdult.getId(), savedNewResponsibleValue.getId());
                assertEquals(1, savedNewResponsibleValue.getStudents().size());
                assertEquals(ResponsibleAdultType.EMERGENCY_CONTACT, savedNewResponsibleValue.getResponsibleAdultType());

                // student
                Student linkedStudent = savedNewResponsibleValue.getStudents().stream().findAny().orElseThrow();

                assertEquals(savedStudentValue.getId(), linkedStudent.getId());
                assertEquals(newResponsibleAdult.getId(), savedStudentValue.getResponsibleAdult().getId());
                assertEquals(StudentRelationshipType.GRANDPARENT, savedStudentValue.getStudentRelationshipType());
                assertNull(savedStudentValue.getWithoutResponsibleSince());

                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(savedStudentValue.getId(), savedStudentValue.getCustomerId()));

            }

            private static Stream<Arguments> booleanValuesProvider() {
                return Stream.of(
                        Arguments.of(true),
                        Arguments.of(false)
                );
            }

            @ParameterizedTest
            @MethodSource("booleanValuesProvider")
            @DisplayName("deve realizar a transferência do estudante menor de idade independente da configuração estar ou não ligada")
            void shouldTransferRegardlessOfCustomerConfiguration(boolean isActive) {
                dto = new TransferStudentToAnotherResponsibleDTO(newResponsibleAdult.getId(), ResponsibleAdultType.EMERGENCY_CONTACT, StudentRelationshipType.GRANDPARENT);
                student.setWithoutResponsibleSince(LocalDate.now().minusDays(10));

                // config do customer
                customer.setRequireResponsibleForMinor(isActive);
                customer.setRequireResponsibleForMinorSince(LocalDate.now());

                if (!isActive) {
                    customer.setRequireResponsibleForMinorSince(null);
                }

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(dto.newResponsibleAdultId())).thenReturn(Optional.of(newResponsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId());

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedStudentValue = studentArgCaptor.getValue();

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedNewResponsibleValue = responsibleArgCaptor.getValue();

                // deve ter removido do responsável atual
                assertTrue(responsibleAdult.getStudents().isEmpty());

                // no novo, deve realizar o vínculo
                assertEquals(newResponsibleAdult.getId(), savedNewResponsibleValue.getId());
                assertEquals(1, savedNewResponsibleValue.getStudents().size());
                assertEquals(ResponsibleAdultType.EMERGENCY_CONTACT, savedNewResponsibleValue.getResponsibleAdultType());

                // student
                Student linkedStudent = savedNewResponsibleValue.getStudents().stream().findAny().orElseThrow();

                assertEquals(savedStudentValue.getId(), linkedStudent.getId());
                assertEquals(newResponsibleAdult.getId(), savedStudentValue.getResponsibleAdult().getId());
                assertEquals(StudentRelationshipType.GRANDPARENT, savedStudentValue.getStudentRelationshipType());
                assertNull(savedStudentValue.getWithoutResponsibleSince());

                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(savedStudentValue.getId(), savedStudentValue.getCustomerId()));
            }

            @Test
            @DisplayName("deve realizar a transferência quando o estudante faz 18 anos amanhã (ainda menor hoje)")
            void shouldTransferWhenStudentTurns18Tomorrow() {
                LocalDate today = LocalDate.now();
                student.setBirthdate(today.minusYears(18).plusDays(1)); // faz 18 anos amanhã -> ainda menor hoje

                dto = new TransferStudentToAnotherResponsibleDTO(newResponsibleAdult.getId(), ResponsibleAdultType.EMERGENCY_CONTACT, StudentRelationshipType.GRANDPARENT);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(dto.newResponsibleAdultId())).thenReturn(Optional.of(newResponsibleAdult));
                when(customerTimeService.today()).thenReturn(today);
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId());

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedStudentValue = studentArgCaptor.getValue();

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedNewResponsibleValue = responsibleArgCaptor.getValue();

                // deve ter removido do responsável atual
                assertTrue(responsibleAdult.getStudents().isEmpty());

                // no novo, deve realizar o vínculo
                assertEquals(newResponsibleAdult.getId(), savedNewResponsibleValue.getId());
                assertEquals(1, savedNewResponsibleValue.getStudents().size());

                assertEquals(newResponsibleAdult.getId(), savedStudentValue.getResponsibleAdult().getId());
                assertEquals(StudentRelationshipType.GRANDPARENT, savedStudentValue.getStudentRelationshipType());

                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(savedStudentValue.getId(), savedStudentValue.getCustomerId()));
            }

            @Test
            @DisplayName("deve realizar a transferência quando o novo responsável tiver apenas uma vaga restante (count = limit - 1)")
            void shouldTransferWhenNewResponsibleAdultHasOneSlotLeft() {
                long oneSlotLeft = customer.getPlan().getMaxStudentsPerResponsible() - 1L;

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(dto.newResponsibleAdultId())).thenReturn(Optional.of(newResponsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(oneSlotLeft);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId());

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedStudentValue = studentArgCaptor.getValue();

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedNewResponsibleValue = responsibleArgCaptor.getValue();

                // deve ter removido do responsável atual
                assertTrue(responsibleAdult.getStudents().isEmpty());

                // no novo, deve realizar o vínculo
                assertEquals(newResponsibleAdult.getId(), savedNewResponsibleValue.getId());
                assertTrue(savedNewResponsibleValue.getStudents().contains(student));
                assertEquals(newResponsibleAdult.getId(), savedStudentValue.getResponsibleAdult().getId());

                verify(studentRepository, times(1)).countByResponsibleAdultId(newResponsibleAdult.getId());
                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(savedStudentValue.getId(), savedStudentValue.getCustomerId()));
            }

            @Test
            @DisplayName("deve atribuir ao novo responsável o tipo de responsável informado no dto")
            void shouldSetResponsibleAdultTypeOnNewResponsibleAdult() {
                dto = new TransferStudentToAnotherResponsibleDTO(newResponsibleAdult.getId(), ResponsibleAdultType.EMERGENCY_CONTACT, StudentRelationshipType.PARENT);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(dto.newResponsibleAdultId())).thenReturn(Optional.of(newResponsibleAdult));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId());

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedNewResponsibleValue = responsibleArgCaptor.getValue();

                assertEquals(newResponsibleAdult.getId(), savedNewResponsibleValue.getId());
                assertEquals(ResponsibleAdultType.EMERGENCY_CONTACT, savedNewResponsibleValue.getResponsibleAdultType());

                // o responsável atual não deve ter o tipo alterado
                assertEquals(ResponsibleAdultType.LEGAL_RESPONSIBLE, responsibleAdult.getResponsibleAdultType());
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class,
                        () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(responsibleAdultRepository, studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenCurrentResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("ResponsibleAdult não encontrado para o usuário autenticado", ex.getMessage());
                
                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(studentRepository, customerRepository, customerTimeService, eventPublisher);

            }

            @Test
            void shouldThrowInactiveAccountExceptionWhenCurrentResponsibleAdultIsInactive() {
                responsibleAdult.setStatus(GeneralStatus.INACTIVE);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("O responsável autenticado está desativado no sistema", ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Student não encontrado pelo ID: " + student.getId() , ex.getMessage());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowIllegalArgumentExceptionWhenStudentIsAdult() {
                LocalDate today = LocalDate.now();
                student.setBirthdate(today.minusYears(25)); 

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(today);

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Operação permitida apenas para estudantes menores de idade.", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            void shouldThrowWhenStudentTurns18Today() {
                LocalDate today = LocalDate.now();
                student.setBirthdate(today.minusYears(18)); // faz 18 anos hoje -> já é maior

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(today);

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Operação permitida apenas para estudantes menores de idade.", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante a ser transferido não tem um responsável vinculado")
            void shouldThrowStudentNotAssociatedWithResponsibleAdultExceptionWhenStudentHasNoResponsible() {
                student.setResponsibleAdult(null);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                StudentNotAssociatedWithResponsibleAdultException ex = assertThrows(StudentNotAssociatedWithResponsibleAdultException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("O estudante informado não está vinculado ao responsável autenticado", ex.getMessage());

                // deve manter sem responsável
                assertNull(student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);

            }

            @Test
            @DisplayName("deve lançar exception quando o estudante já pertence ao responsável a ser transferido")
            void shouldThrowStudentNotAssociatedWithResponsibleAdultExceptionWhenStudentBelongsToAnotherResponsible() {
                newResponsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                StudentNotAssociatedWithResponsibleAdultException ex = assertThrows(StudentNotAssociatedWithResponsibleAdultException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("O estudante informado não está vinculado ao responsável autenticado", ex.getMessage());

                // não deve ter mudado
                assertEquals(student.getResponsibleAdult(), newResponsibleAdult);

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o aluno informado é maior de idade")
            void shouldThrowStudentNotAssociatedExceptionWhenAdultStudentIsNotLinked() {
                student.setBirthdate(LocalDate.now().minusYears(18));

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Operação permitida apenas para estudantes menores de idade.", ex.getMessage());

                // confirma maioridade
                assertEquals(18, Period.between(student.getBirthdate(), LocalDate.now()).getYears());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);

            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenNewResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(newResponsibleAdult.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("ResponsibleAdult não encontrado pelo ID: " + newResponsibleAdult.getId(), ex.getMessage());

                verify(responsibleAdultRepository, never()).save(any());
                
                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            void shouldThrowCustomerMismatchExceptionWhenNewResponsibleAdultIsFromAnotherCustomer() {
                ResponsibleAdult newResponsibleFromAnotherCustomer = new ResponsibleAdult(
                        newResponsibleAdult.getId(),
                        responsibleAccount,
                        "newResponsible",
                        "another customer",
                        "33998224725",
                        "+5592998877665",
                        null,
                        ResponsibleAdultType.LEGAL_RESPONSIBLE,
                        null,
                        LocalDate.of(1982, 7, 9),
                        GeneralStatus.ACTIVE,
                        Instant.now().minus(20, ChronoUnit.DAYS),
                        Instant.now().minus(1, ChronoUnit.DAYS),
                        null
                );
                newResponsibleFromAnotherCustomer.assignCustomer(UUID.randomUUID());

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(newResponsibleAdult.getId())).thenReturn(Optional.of(newResponsibleFromAnotherCustomer));

                CustomerMismatchException ex = assertThrows(CustomerMismatchException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Divergência entre customer identificada entre as entidades.", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(newResponsibleFromAnotherCustomer.getStudents().isEmpty());

                verify(responsibleAdultRepository, never()).save(any());

                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo responsável informado é o mesmo responsável autenticado")
            void shouldThrowCannotTransferStudentToSameResponsibleAdultExceptionWhenNewIsSameAsCurrent() {
                // novo responsável informado é o próprio responsável autenticado
                dto = new TransferStudentToAnotherResponsibleDTO(responsibleAdult.getId(), ResponsibleAdultType.LEGAL_RESPONSIBLE, StudentRelationshipType.PARENT);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(responsibleAdult.getId())).thenReturn(Optional.of(responsibleAdult));

                CannotTransferStudentToSameResponsibleAdultException ex = assertThrows(CannotTransferStudentToSameResponsibleAdultException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Não é possível transferir o estudante para o mesmo responsável", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(responsibleAdult.getStudents().contains(student));

                verify(responsibleAdultRepository, never()).save(any());

                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            void shouldThrowInactiveAccountExceptionWhenNewResponsibleAdultIsInactive() {
                newResponsibleAdult.setStatus(GeneralStatus.INACTIVE);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(newResponsibleAdult.getId())).thenReturn(Optional.of(newResponsibleAdult));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("O novo responsável está desativado no sistema", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(newResponsibleAdult.getStudents().isEmpty());

                verify(responsibleAdultRepository, never()).save(any());

                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o limite de vínculo com estudantes do novo responsável for igual ao limite (count = limit)")
            void shouldThrowResponsibleAdultStudentLimitExceededExceptionWhenNewResponsibleIsAtLimit() {
                long limit = customer.getPlan().getMaxStudentsPerResponsible();

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(newResponsibleAdult.getId())).thenReturn(Optional.of(newResponsibleAdult));
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(limit);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                ResponsibleAdultStudentLimitExceededException ex = assertThrows(ResponsibleAdultStudentLimitExceededException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("O responsável atingiu a quantidade máxima permitida de estudantes", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(newResponsibleAdult.getStudents().isEmpty());

                verify(responsibleAdultRepository, never()).save(any());
                verify(studentRepository, never()).save(any());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(eventPublisher);
            }

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(responsibleAdultRepository.findById(newResponsibleAdult.getId())).thenReturn(Optional.of(newResponsibleAdult));
                when(studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId())).thenReturn(0L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> responsibleAdultService.transferStudentToAnotherResponsible(dto, student.getId()));

                assertEquals("Customer não encontrado", ex.getMessage());

                // o vínculo com o responsável atual deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(newResponsibleAdult.getStudents().isEmpty());

                verify(responsibleAdultRepository, never()).save(any());
                verify(studentRepository, never()).save(any());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(eventPublisher);
            }
        }
    }

    @Nested
    class removeStudent {
        
        @Nested
        class successCases {

            @Test
            void shouldRemoveAdultStudentEvenWhenCustomerRequiresResponsible() {
                student.setBirthdate(LocalDate.now().minusYears(20));
                student.setWithoutResponsibleSince(null);
                
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.removeStudent(student.getId());

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // desvínculo de ambos os lados
                assertTrue(savedValue.getStudents().isEmpty());
                assertNull(student.getResponsibleAdult());
                
                assertNotNull(student.getWithoutResponsibleSince());

                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(eq(getCurrentTenant()));
                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));

            }

            @Test
            @DisplayName("deve remover o estudante menor de idade quando o customer não requer um responsável")
            void shouldRemoveMinorStudentWhenCustomerDoesNotRequireResponsible() {
                student.setBirthdate(LocalDate.now().minusYears(17));
                student.setWithoutResponsibleSince(null);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(false);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.removeStudent(student.getId());

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // desvínculo de ambos os lados
                assertTrue(savedValue.getStudents().isEmpty());
                assertNull(student.getResponsibleAdult());

                assertNotNull(student.getWithoutResponsibleSince());

                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(eq(getCurrentTenant()));
                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));

            }

            private static Stream<Arguments> booleanValuesProvider() {
                return Stream.of(
                        Arguments.of(true),
                        Arguments.of(false)
                );
            }

            @ParameterizedTest
            @MethodSource("booleanValuesProvider")
            @DisplayName("deve remover o estudante quando ele estiver completando 18 hoje com ou sem a configuração do customer ligada")
            void shouldRemoveStudentWhenTurns18Today(boolean isActive) {
                student.setBirthdate(LocalDate.now().minusYears(18)); // completa 18 hoje
                student.setWithoutResponsibleSince(null);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(isActive);
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                responsibleAdultService.removeStudent(student.getId());

                verify(responsibleAdultRepository, times(1)).save(responsibleArgCaptor.capture());
                ResponsibleAdult savedValue = responsibleArgCaptor.getValue();

                // desvínculo de ambos os lados
                assertTrue(savedValue.getStudents().isEmpty());
                assertNull(student.getResponsibleAdult());

                assertNotNull(student.getWithoutResponsibleSince());

                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(eq(getCurrentTenant()));
                verify(eventPublisher, times(1)).publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));

            }
        }
        
        @Nested
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class,
                        () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Usuário não autenticado", ex.getMessage());

                // o vínculo deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());

                verifyNoInteractions(responsibleAdultRepository, studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Entidade ResponsibleAdult não encontrada pelo email: " + responsibleEmail, ex.getMessage());

                // o vínculo deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowInactiveAccountExceptionWhenResponsibleAdultIsInactive() {
                responsibleAdult.setStatus(GeneralStatus.INACTIVE);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("O responsável autenticado está desativado no sistema", ex.getMessage());

                // o vínculo deve ser mantido
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(responsibleAdult.getStudents().contains(student));

                verifyNoMoreInteractions(responsibleAdultRepository);

                verifyNoInteractions(studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Estudante não encontrado pelo ID: " + student.getId(), ex.getMessage());

                // nenhum vínculo deve ser alterado
                assertTrue(responsibleAdult.getStudents().contains(student));

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            void shouldThrowCustomerMismatchExceptionWhenCustomersDiffer() {
                ResponsibleAdult responsibleWithDifferentCustomer = new ResponsibleAdult(
                        UUID.randomUUID(),
                        responsibleAccount,
                        "Mariana",
                        "Almeida",
                        "52998224725",
                        "+5575998877665",
                        null,
                        ResponsibleAdultType.LEGAL_RESPONSIBLE,
                        null,
                        LocalDate.of(1982, 7, 9),
                        GeneralStatus.ACTIVE,
                        Instant.now().minus(20, ChronoUnit.DAYS),
                        Instant.now().minus(1, ChronoUnit.DAYS),
                        null
                );
                responsibleWithDifferentCustomer.assignCustomer(UUID.randomUUID());

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleWithDifferentCustomer));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));

                CustomerMismatchException ex = assertThrows(CustomerMismatchException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Divergência entre customer identificada entre as entidades.", ex.getMessage());

                // nenhum vínculo deve ser alterado
                assertEquals(responsibleAdult, student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante é menor e o customer está com a configuração ligada")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenMinorAndCustomerRequires() {
                student.setBirthdate(LocalDate.now().minusYears(17)); // estudante menor
                student.setWithoutResponsibleSince(null);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(MinorStudentResponsibleAdultTransferRequiredException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Não é possível seguir com a operação, é necessário vincular um novo responsável ao estudante menor de idade.", ex.getMessage());

                // o vínculo deve ser mantido de ambos os lados
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(responsibleAdult.getStudents().contains(student));
                assertNull(student.getWithoutResponsibleSince());

                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(getCurrentTenant());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante faz 18 anos apenas amanha")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenStudentTurns18Tomorrow() {
                LocalDate today = LocalDate.now();
                student.setBirthdate(today.minusYears(18).plusDays(1)); // faz 18 anos amanhã
                student.setWithoutResponsibleSince(null);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(today);
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(MinorStudentResponsibleAdultTransferRequiredException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("Não é possível seguir com a operação, é necessário vincular um novo responsável ao estudante menor de idade.", ex.getMessage());

                // o vínculo deve ser mantido de ambos os lados
                assertEquals(responsibleAdult, student.getResponsibleAdult());
                assertTrue(responsibleAdult.getStudents().contains(student));
                assertNull(student.getWithoutResponsibleSince());

                verify(customerRepository, times(1)).findRequireResponsibleForMinorById(getCurrentTenant());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante não tem um responsável vínculado")
            void shouldThrowStudentNotAssociatedWithResponsibleAdultExceptionWhenStudentHasNoResponsible() {
                responsibleAdult.removeStudent(student); // estudante sem responsável vinculado

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                StudentNotAssociatedWithResponsibleAdultException ex = assertThrows(StudentNotAssociatedWithResponsibleAdultException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("O estudante informado não está vinculado ao responsável autenticado", ex.getMessage());

                assertNull(student.getResponsibleAdult());

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante pertence a outro responsável, e não ao responsável autenticado")
            void shouldThrowStudentNotAssociatedWithResponsibleAdultExceptionWhenStudentBelongsToAnotherResponsible() {
                ResponsibleAdult anotherResponsibleAdult = new ResponsibleAdult(
                        UUID.randomUUID(),
                        responsibleAccount,
                        "Carlos",
                        "Souza",
                        "11144477735",
                        "+5575988776655",
                        null,
                        ResponsibleAdultType.LEGAL_RESPONSIBLE,
                        null,
                        LocalDate.of(1979, 3, 15),
                        GeneralStatus.ACTIVE,
                        Instant.now().minus(20, ChronoUnit.DAYS),
                        Instant.now().minus(1, ChronoUnit.DAYS),
                        null
                );
                anotherResponsibleAdult.assignCustomer(customer.getId());

                responsibleAdult.removeStudent(student);
                anotherResponsibleAdult.addStudent(student);

                when(responsibleAdultRepository.findByEmail(responsibleEmail)).thenReturn(Optional.of(responsibleAdult));
                when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                StudentNotAssociatedWithResponsibleAdultException ex = assertThrows(StudentNotAssociatedWithResponsibleAdultException.class, () -> responsibleAdultService.removeStudent(student.getId()));

                assertEquals("O estudante informado não está vinculado ao responsável autenticado", ex.getMessage());

                // o vínculo com o outro responsável deve ser mantido
                assertEquals(anotherResponsibleAdult, student.getResponsibleAdult());
                assertTrue(anotherResponsibleAdult.getStudents().contains(student));

                verifyNoMoreInteractions(responsibleAdultRepository, studentRepository);

                verifyNoInteractions(customerRepository, eventPublisher);
            }
        }
    }

}