package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.StudentRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.StudentResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.request.AddressUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.InstitutionUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.ResponsibleAdultLinkRequestDTO;
import com.travel_system.backend_app.model.dtos.request.StudentInstitutionRequestDTO;
import com.travel_system.backend_app.model.dtos.request.StudentUpdateDTO;
import com.travel_system.backend_app.model.dtos.response.AddressResponseDTO;
import com.travel_system.backend_app.model.dtos.response.StudentEnrollmentResponseDTO;
import com.travel_system.backend_app.model.dtos.response.StudentResponseDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.hibernate.annotations.DiscriminatorFormula;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.OngoingStubbing;
import org.springframework.cglib.core.Local;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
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

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static com.travel_system.backend_app.infrastructure.TenantContext.setCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();
        studentEmail = "student@email.com";

        // autenticação
        Authentication auth = new UsernamePasswordAuthenticationToken(
                studentEmail,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        SecurityContextHolder.getContext().setAuthentication(auth);

        // seta customerId
        TenantContext.setCurrentTenant(customerId);

        userAccount = new UserAccount(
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

        UUID studentId = UUID.randomUUID();
        UUID addressId = UUID.randomUUID();

        // entidade
        Address address = new Address(
                addressId,
                "Rua Barão de Cotegipe",
                412,
                "Centro",
                "Feira de Santana",
                "44002-000",
                "Casa 01"
        );

        student = new Student(
                studentId,
                userAccount,
                "Lucas",
                "Almeida",
                "+5575991122334",
                address,
                "39053344705",
                null,
                LocalDate.of(2004, 3, 18),
                GeneralStatus.ACTIVE,
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null
        );
        student.setStudentShift(new HashSet<>(Set.of(Shift.MORNING)));
        student.assignCustomer(customerId);

        // dtos auxiliares
        AddressResponseDTO addressResponseDTO = new AddressResponseDTO(
                addressId,
                "Rua Barão de Cotegipe",
                412,
                "Centro",
                "Feira de Santana",
                "44002-000",
                "Casa 01"
        );

        StudentEnrollmentResponseDTO enrollmentResponseDTO = new StudentEnrollmentResponseDTO(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Universidade Estadual de Feira de Santana",
                UUID.randomUUID(),
                "Engenharia Civil",
                "2026.1",
                GeneralStatus.ACTIVE
        );

        studentResponseDTO = new StudentResponseDTO(
                studentId,
                "Lucas",
                "Almeida",
                "student@email.com",
                "+5575991122334",
                "39053344705",
                GeneralStatus.ACTIVE,
                null,
                student.getBirthdate(),
                addressResponseDTO,
                List.of(enrollmentResponseDTO),
                null,
                Set.of(Shift.MORNING),
                customerId,
                Instant.now().minus(20, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );

        customer = new Customer(
                customerId,
                "Transporte Universitário FSA",
                "transporte-universitario-fsa",
                "Transporte Universitário Feira de Santana LTDA",
                "11222333000181",
                "contato@transportefsa.com",
                "+5575933334444",
                GeneralStatus.ACTIVE,
                null,
                ClientSector.PRIVATE_CLIENT,
                null,
                null,
                null,
                null,
                false,
                true,
                null,
                30,
                30,
                7,
                CustomerPlan.LITE,
                new HashSet<>(Set.of(Shift.MORNING, Shift.NIGHT)),
                new HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)),
                "America/Sao_Paulo",
                true,
                Instant.now().minus(60, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );

        UserAccount responsibleAccount = new UserAccount(
                UUID.randomUUID(),
                "responsible@email.com",
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.RESPONSIBLE_ADULT,
                true,
                null,
                Instant.now().minus(40, ChronoUnit.DAYS),
                LocalDate.now().minusDays(40),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS)
        );

        responsible = new ResponsibleAdult(
                UUID.randomUUID(),
                responsibleAccount,
                "Mariana",
                "Almeida",
                "52998224725",
                "+5575988776655",
                null,
                ResponsibleAdultType.LEGAL_RESPONSIBLE,
                null,
                LocalDate.of(1980, 7, 22),
                GeneralStatus.ACTIVE,
                Instant.now().minus(30, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null
        );
        responsible.assignCustomer(customerId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.removeCurrentTenant();
        SecurityContextHolder.clearContext();
    }

    @InjectMocks
    private StudentService studentService;

    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private UserAccountService userAccountService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private ResponsibleAdultRepository responsibleAdultRepository;
    @Mock
    private InstitutionRepository institutionRepository;
    @Mock
    private InstitutionCourseRepository institutionCourseRepository;
    @Mock
    private StudentEnrollmentRepository studentEnrollmentRepository;
    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private StudentResponseMapper studentResponseMapper;
    @Mock
    private StudentRequestMapper studentRequestMapper;

    private UserAccount userAccount;
    private Student student;
    private Customer customer;
    private ResponsibleAdult responsible;

    private StudentResponseDTO studentResponseDTO;
    private String studentEmail;

    private final ArgumentCaptor<Student> studentArgCaptor = ArgumentCaptor.forClass(Student.class);

    @Nested
    class getAllStudents {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve retornar um page contendo os estudantes mapeamentos quando o tenant está setado")
            void shouldReturnMappedStudentsPageWhenTenantIsSet() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudents(null, null, null, null, null, null, null, pageable);

                assertNotNull(result);

                // page
                assertEquals(2, result.getTotalPages());
                assertEquals(1, result.getContent().size());
                assertEquals(studentResponseDTO, result.getContent().getFirst());

                assertEquals(20, result.getTotalElements());
                assertEquals(15, result.getSize());
                assertEquals(0, result.getNumber());
                assertTrue(result.isFirst());
                assertFalse(result.isLast());

                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve fazer com que o email seja normalizado em lowercase antes de enviar à query")
            void shouldLowercaseEmailBeforeQuerying() {
                String email = "STUdenT@eMail.com";
                String normalizedEmail = "student@email.com";

                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        eq(normalizedEmail),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudents(email, null, null, null, null, null, null, pageable);

                assertNotNull(result);

                // o repositório deve receber o email já normalizado em minúsculas
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                eq(normalizedEmail),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve converter os valores vazios para null automaticamente")
            void shouldConvertBlankFiltersToNull() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                // filtros de texto vazios ou só com espaços
                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        "", "   ", "", "  ", "\t", null, null, pageable
                );

                assertEquals(1, result.getContent().size());
                assertSame(studentResponseDTO, result.getContent().getFirst());

                // todos os filtros vazios devem chegar como null no repositório
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve remover espaços extras do início e do fim dos filtros antes de enviar à query")
            void shouldTrimFilterValues() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                // filtros com espaços no início/fim (e espaços internos que devem ser mantidos)
                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        "  student@email.com  ",
                        "  Lucas ",
                        "\tAlmeida\t",
                        " Santa Mônica ",
                        "   Universidade Estadual   ",
                        null,
                        null,
                        pageable
                );

                assertEquals(1, result.getContent().size());
                assertSame(studentResponseDTO, result.getContent().getFirst());

                // o repositório deve receber os valores sem as bordas em branco
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                eq("student@email.com"),
                                eq("Lucas"),
                                eq("Almeida"),
                                eq("Santa Mônica"),
                                eq("Universidade Estadual"),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve passar o nome dos enuns de institutionType e Shift quando eles forem informados")
            void shouldPassEnumNamesWhenInstitutionTypeAndShiftAreProvided() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        null,
                        null,
                        null,
                        null,
                        null,
                        InstitutionType.UNIVERSITY,
                        Shift.MORNING,
                        pageable
                );

                assertEquals(1, result.getContent().size());
                assertSame(studentResponseDTO, result.getContent().getFirst());

                // o repositório deve receber os valores sem as bordas em branco
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(InstitutionType.UNIVERSITY.name()),
                                eq(Shift.MORNING.name()),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve passar null para os enuns institutionType e Shift quando eles não forem informados")
            void shouldPassNullWhenInstitutionTypeAndShiftAreNull() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        pageable
                );

                assertEquals(1, result.getContent().size());
                assertSame(studentResponseDTO, result.getContent().getFirst());

                // o repositório deve receber os valores sem as bordas em branco
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(), // deve ser null
                                isNull(), // deve ser null
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve ignorar o sort do Page, mantendo o numero de páginas e o tamanho")
            void shouldIgnoreSortAndKeepPageNumberAndSize() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> pageMock = new PageImpl<>(List.of(student), pageable, 20);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(pageMock);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        pageable
                );

                assertEquals(1, result.getContent().size());
                assertSame(studentResponseDTO, result.getContent().getFirst());

                // sem sort
                assertTrue(result.getPageable().getSort().isUnsorted());
                // numero de páginas
                assertEquals(2, result.getTotalPages());
                // tamanho
                assertEquals(15, result.getPageable().getPageSize());

                // o repositório deve receber os valores sem as bordas em branco
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );

                verify(studentResponseMapper, times(1)).toDTO(student);
            }

            @Test
            @DisplayName("deve retornar uma Page vazia quando nenhum estudante corresponder com a busca")
            void shouldReturnEmptyPageWhenNoStudentsMatch() {
                Pageable pageable = PageRequest.of(0, 15);

                when(studentRepository.findAllByOptionalFilters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(Page.empty());

                Page<StudentResponseDTO> result = studentService.getAllStudents(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        pageable
                );

                assertEquals(0, result.getContent().size());

                // o repositório deve receber os valores sem as bordas em branco
                verify(studentRepository, times(1))
                        .findAllByOptionalFilters(
                                eq(getCurrentTenant()),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                isNull(),
                                eq(pageable)
                        );
            }
        }

        // error case
        @Test
        @DisplayName("deve lançar exception quando o tenant for null")
        void shouldThrowExceptionWhenTenantIsNull() {
            setCurrentTenant(null);

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> studentService.getAllStudents(null, null, null, null, null, null, null, null));

            assertEquals("Usuário sem Customer vinculado", ex.getMessage());

            verifyNoInteractions(studentRepository, studentResponseMapper);
        }
    }

    @Nested
    class getAllStudentsByInstitution {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve retornar o Page de estudantes corretamente quando os cursos são informados")
            void shouldFilterByCoursesWhenCourseIdsAreProvided() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 20);

                Set<UUID> courseIds = Set.of(UUID.randomUUID(), UUID.randomUUID());

                when(studentRepository.findAllByInstitution(
                        eq(getCurrentTenant()),
                        any(),
                        eq(true),
                        eq(courseIds),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudentsByInstitution(null, courseIds, pageable);

                assertEquals(2, result.getTotalPages());
                assertEquals(1, result.getContent().size());
                assertEquals(studentResponseDTO, result.getContent().getFirst());

                assertEquals(20, result.getTotalElements());
                assertEquals(15, result.getSize());
                assertEquals(0, result.getNumber());
                assertTrue(result.isFirst());
                assertFalse(result.isLast());

                verify(studentRepository, times(1)).findAllByInstitution(
                        eq(getCurrentTenant()),
                        isNull(),
                        eq(true),
                        eq(courseIds),
                        eq(pageable)
                );
            }

            @Test
            @DisplayName("deve retornar o Page de estudantes sem filtrar pelos cursos quando não forem informados")
            void shouldNotFilterByCoursesWhenCourseIdsAreEmpty() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 20);

                Set<UUID> emptyCourseIds = Set.of();
                UUID institutionId = UUID.randomUUID();

                when(studentRepository.findAllByInstitution(
                        eq(getCurrentTenant()),
                        eq(institutionId),
                        eq(false),
                        eq(List.of(institutionId)), // placeholder: evita "IN ()" inválido no SQL
                        eq(pageable)
                )).thenReturn(mockPage);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudentsByInstitution(institutionId, emptyCourseIds, pageable);

                assertEquals(2, result.getTotalPages());
                assertEquals(1, result.getContent().size());
                assertEquals(studentResponseDTO, result.getContent().getFirst());

                assertEquals(20, result.getTotalElements());
                assertEquals(15, result.getSize());
                assertEquals(0, result.getNumber());
                assertTrue(result.isFirst());
                assertFalse(result.isLast());

                verify(studentRepository, times(1)).findAllByInstitution(
                        eq(getCurrentTenant()),
                        eq(institutionId),
                        eq(false),
                        eq(List.of(institutionId)),
                        eq(pageable)
                );
            }

            @Test
            @DisplayName("deve ignorar o sort, mantendo o mapeamento com o mesmo número e páginas e o tamanho")
            void shouldIgnoreSortAndKeepPageNumberAndSize() {
                Pageable pageable = PageRequest.of(0, 15);
                PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 20);

                Set<UUID> emptyCourseIds = Set.of();
                UUID institutionId = UUID.randomUUID();

                when(studentRepository.findAllByInstitution(
                        eq(getCurrentTenant()),
                        eq(institutionId),
                        eq(false),
                        eq(List.of(institutionId)),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                Page<StudentResponseDTO> result = studentService.getAllStudentsByInstitution(institutionId, emptyCourseIds, pageable);

                assertEquals(1, result.getContent().size());
                assertEquals(studentResponseDTO, result.getContent().getFirst());

                // tamanho, páginas e unsorted, respectivamente
                assertEquals(15, result.getPageable().getPageSize());
                assertEquals(2, result.getTotalPages());
                assertTrue(result.getPageable().getSort().isUnsorted());

            }

            @Test
            @DisplayName("deve retornar um empty page quando não houverem estudantes correspondentes")
            void shouldReturnEmptyPageWhenNoStudentsFound() {
                Pageable pageable = PageRequest.of(0, 15);

                Set<UUID> emptyCourseIds = Set.of();
                UUID institutionId = UUID.randomUUID();

                when(studentRepository.findAllByInstitution(
                        eq(getCurrentTenant()),
                        eq(institutionId),
                        eq(false),
                        eq(List.of(institutionId)),
                        eq(pageable)
                )).thenReturn(Page.empty());
                
                Page<StudentResponseDTO> result = studentService.getAllStudentsByInstitution(institutionId, emptyCourseIds, pageable);

                assertTrue(result.isEmpty());
                assertEquals(0, result.getContent().size());

                verify(studentRepository, times(1)).findAllByInstitution(
                        eq(getCurrentTenant()),
                        eq(institutionId),
                        eq(false),
                        eq(List.of(institutionId)),
                        eq(pageable)
                );

            }
        }

        @Test
        @DisplayName("deve lançar exception quando o tenant não estiver definido")
        void shouldThrowExceptionWhenTenantIsNull() {
            setCurrentTenant(null);

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> studentService.getAllStudentsByInstitution(UUID.randomUUID(), Set.of(), null));

            assertEquals("Usuário sem customer ID", ex.getMessage());

            verifyNoInteractions(studentRepository, studentResponseMapper);
        }
    }

    @Nested
    class getStudentById {

        @Test
        @DisplayName("deve retornar o estudante quando o id informado for correspondente")
        void shouldReturnStudentWhenIdExists() {
            when(studentRepository.findById(student.getId())).thenReturn(Optional.of(student));
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            StudentResponseDTO result = studentService.getStudentById(student.getId());

            assertNotNull(result);

            assertEquals(result.id(), student.getId());
            assertEquals(result.cpf(), student.getCpf());

            verify(studentRepository, times(1)).findById(any());
            verify(studentResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("deve lançar not found quando o id estudante não corresponder a nenhum registro no banco")
        void shouldThrowEntityNotFoundExceptionWhenStudentDoesNotExist() {
            when(studentRepository.findById(student.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.getStudentById(student.getId()));

            assertEquals("Estudante não encontrado", ex.getMessage());

            verifyNoMoreInteractions(studentRepository);
            verifyNoInteractions(studentResponseMapper);
        }
    }

    @Nested
    class getStudentByCpf {

        @Test
        @DisplayName("deve retornar o estudante com o cpf corretamente formatado")
        void shouldReturnStudentWhenCpfIsFormatted() {
            when(studentRepository.findByCpf(student.getCpf())).thenReturn(Optional.of(student));
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            StudentResponseDTO result = studentService.getStudentByCpf("390.533.447-05");

            assertEquals(student.getCpf(), result.cpf());

            verify(studentRepository, times(1)).findByCpf(any());
            verify(studentResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("deve retornar o estudante quando o cpf tem apenas digitos")
        void shouldReturnStudentWhenCpfHasOnlyDigits() {
            when(studentRepository.findByCpf("39053344705")).thenReturn(Optional.of(student));
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            StudentResponseDTO result = studentService.getStudentByCpf("39053344705");

            assertNotNull(result);
            assertEquals(student.getCpf(), result.cpf());

            verify(studentRepository, times(1)).findByCpf("39053344705");
            verify(studentResponseMapper, times(1)).toDTO(student);
        }

        @Test
        @DisplayName("deve lançar not found quando o cpf informado não corresponder a nenhum registro no banco")
        void shouldThrowEntityNotFoundExceptionWhenCpfNotFound() {
            when(studentRepository.findByCpf(any())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.getStudentByCpf("123.134.333-93"));

            assertEquals("Estudante não encontrado", ex.getMessage());

            verifyNoMoreInteractions(studentRepository);
            verifyNoInteractions(studentResponseMapper);
        }
    }

    @Nested
    class getStudentsByStatus {

        @Test
        @DisplayName("deve retornar os estudantes com o status correspondente")
        void shouldReturnStudentsWithGivenStatus() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 20);

            when(studentRepository.findAllByStatus(GeneralStatus.INACTIVE, pageable)).thenReturn(mockPage);
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            Page<StudentResponseDTO> result = studentService.getStudentsByStatus(GeneralStatus.INACTIVE, pageable);

            assertNotNull(result);

            // page
            assertEquals(2, result.getTotalPages());
            assertEquals(1, result.getContent().size());
            assertEquals(studentResponseDTO, result.getContent().getFirst());

            assertEquals(20, result.getTotalElements());
            assertEquals(15, result.getSize());
            assertEquals(0, result.getNumber());

            // resultado
            verify(studentRepository, times(1)).findAllByStatus(any(), eq(pageable));
            verify(studentResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("deve setar ativo como padrão caso o status seja null")
        void shouldDefaultToActiveStatusWhenStatusIsNull() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 20);

            when(studentRepository.findAllByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(mockPage);
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            Page<StudentResponseDTO> result = studentService.getStudentsByStatus(null, pageable);

            assertNotNull(result);

            // page
            assertEquals(2, result.getTotalPages());
            assertEquals(1, result.getContent().size());
            assertEquals(studentResponseDTO, result.getContent().getFirst());

            assertEquals(20, result.getTotalElements());
            assertEquals(15, result.getSize());
            assertEquals(0, result.getNumber());

            // resultado
            verify(studentRepository, times(1)).findAllByStatus(eq(GeneralStatus.ACTIVE), eq(pageable));
            verify(studentResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("deve passar a paginação sem modifica-la")
        void shouldPassPageableUnchangedToRepository() {
            PageRequest pageable = PageRequest.of(3, 7);
            PageImpl<Student> mockPage = new PageImpl<>(List.of(student), pageable, 50);

            when(studentRepository.findAllByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(mockPage);
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            Page<StudentResponseDTO> result = studentService.getStudentsByStatus(GeneralStatus.ACTIVE, pageable);

            assertEquals(pageable, result.getPageable());
            assertEquals(3, result.getNumber());
            assertEquals(7, result.getSize());

            verify(studentRepository, times(1)).findAllByStatus(eq(GeneralStatus.ACTIVE), same(pageable));
        }

        @Test
        @DisplayName("deve retornar uma Page vaziia quando não encontrar estudantes")
        void shouldReturnEmptyPageWhenNoStudentsFound() {
            PageRequest pageable = PageRequest.of(3, 7);

            when(studentRepository.findAllByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(Page.empty());

            Page<StudentResponseDTO> result = studentService.getStudentsByStatus(GeneralStatus.ACTIVE, pageable);

            assertTrue(result.isEmpty());

            verify(studentRepository, times(1)).findAllByStatus(eq(GeneralStatus.ACTIVE), same(pageable));

            verifyNoInteractions(studentResponseMapper);
        }
    }

    @Nested
    class getCurrentStudent {

        @Test
        @DisplayName("deve retornar o estudante atual quando ele está autenticado")
        void shouldReturnCurrentStudentWhenAuthenticated() {
            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
            when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

            StudentResponseDTO result = studentService.getCurrentStudent();

            assertEquals(student.getId(), result.id());

            verify(studentRepository, times(1)).findByEmail(studentEmail);
            verify(studentResponseMapper, times(1)).toDTO(student);
        }

        @Test
        @DisplayName("deve lançar not found quando o estudante não for encontrado pelo email")
        void shouldThrowEntityNotFoundExceptionWhenStudentNotFoundForEmail() {
            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.getCurrentStudent());

            assertEquals("Estudante não encontrado: " + studentEmail, ex.getMessage());

            verifyNoMoreInteractions(studentRepository);
            verifyNoInteractions(studentResponseMapper);
        }

        @Test
        @DisplayName("deve propagar a exception de acesso negado quando o user não estiver autenticado")
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            // remove auth
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> studentService.getCurrentStudent());

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(studentRepository, studentResponseMapper);
        }
    }

    @Nested
    class createForExistingAccount {
        StudentProfileDTO studentProfileDTO;

        @BeforeEach
        void setUp() {
            studentProfileDTO = new StudentProfileDTO(
                    new StudentInvitationDTO(Set.of(Shift.MORNING)),
                    new StudentAcceptDTO(
                            "Lucas",
                            "Almeida",
                            "39053344705",
                            "75991122334",
                            LocalDate.of(2004, 3, 18),
                            new AddressRequestDTO(
                                    "Rua Barão de Cotegipe",
                                    412,
                                    "Centro",
                                    "Feira de Santana",
                                    "44002000",
                                    "Casa 01"
                            ),
                            new StudentInstitutionRequestDTO(
                                    UUID.randomUUID(),
                                    Set.of(UUID.randomUUID()),
                                    "2026100123"
                            )
                    )
            );
        }

        @Nested
        @DisplayName("cenários de criação básica do estudante, sem englobar a parte de matrículas e lógica de menor com responsável")
        class successCases {

            @Test
            @DisplayName("deve criar o estudante quando os dados são válidos, quando o limite ainda não foi atingido e a configuração de requerir um responsável está desativada")
            void shouldCreateStudentWhenDataIsValidAndBelowLimit() {
                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(any(), eq(getCurrentTenant())))
                        .thenReturn(Optional.of(new Institution()));

                when(institutionCourseRepository.findActiveByIdsAndInstitutionIgnoringTenant(eq(studentProfileDTO.studentAccept().studentInstitutionRequest().courseIds()), any(), any()))
                        .thenReturn(List.of(new InstitutionCourse()));
                when(studentEnrollmentRepository.existsPoolOfEnrollmentInInstitutionIgnoringTenant(any(), any())).thenReturn(false);

                when(studentRepository.save(student)).thenReturn(student);

                Student result = studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student value = studentArgCaptor.getValue();

                assertEquals(result.getId(), value.getId());
                assertEquals(GeneralStatus.ACTIVE, value.getStatus());
                assertEquals(result.getTelephone(), value.getTelephone());
                assertEquals(result.getStudentShift(), value.getStudentShift());
                assertEquals(result.getUserAccount().getId(), value.getUserAccount().getId());

                assertNull(value.getWithoutResponsibleSince());

                verify(studentRepository, times(1)).countStudentsInThisCustomer(getCurrentTenant());
                verify(studentRequestMapper, times(1)).toEntity(studentProfileDTO);

                verify(customerRepository, times(1)).findById(getCurrentTenant());

                verify(institutionRepository, times(1)).findActiveByIdAndCustomerIdIgnoringTenant(any(), eq(getCurrentTenant()));
                verify(institutionCourseRepository, times(1)).findActiveByIdsAndInstitutionIgnoringTenant(anyCollection(), any(), eq(getCurrentTenant()));
                verify(studentEnrollmentRepository, times(1)).existsPoolOfEnrollmentInInstitutionIgnoringTenant(any(), any());

                verify(customerRepository, never()).findRequireResponsibleForMinorById(getCurrentTenant());
            }

            @Test
            @DisplayName("deve normalizar o telefone antes de checar duplicidade e realizar o save")
            void shouldNormalizeTelephoneBeforeCheckingDuplicityAndSaving() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "(71) 99999-0000",
                                LocalDate.of(2004, 3, 18),
                                null,
                                null
                        )
                );

                when(studentRepository.existsByTelephoneIgnoringTenant(eq("+5571999990000"))).thenReturn(false);
                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(studentRepository.save(student)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                Student result = studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                assertNotNull(result);

                assertEquals(result.getTelephone(), student.getTelephone());

                verify(studentRepository, times(1)).save(any());
                verify(studentRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5571999990000"));
            }

            @Test
            @DisplayName("deve normalizar o cpf antes de checar a duplicidade e realizar o save")
            void shouldNormalizeCpfBeforeCheckingDuplicityAndSaving() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "123.456.789-00",
                                "(71) 99999-0000",
                                LocalDate.of(2004, 3, 18),
                                null,
                                null
                        )
                );

                when(studentRepository.existsByCpfIgnoringTenant(eq("12345678900"))).thenReturn(false);

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(studentRepository.save(student)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                Student result = studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                assertNotNull(result);

                assertEquals(result.getCpf(), student.getCpf());

                verify(studentRepository, times(1)).save(any());
                verify(studentRepository, times(1)).existsByCpfIgnoringTenant(eq("12345678900"));
            }

            @Test
            @DisplayName("deve adicionar ao estudante os turnos no dto de invite")
            void shouldAddInvitationShiftsToStudent() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING, Shift.NIGHT)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "75991122334",
                                LocalDate.of(2004, 3, 18),
                                null,
                                null
                        )
                );

                // estudante sai do mapper sem nenhum turno
                student.setStudentShift(new HashSet<>());

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(studentRepository.save(student)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());

                assertEquals(Set.of(Shift.MORNING, Shift.NIGHT), studentArgCaptor.getValue().getStudentShift());
            }

            @Test
            @DisplayName("deve crar o estudante quando a contagem é uma abaixo do limite (count = limit - 1)")
            void shouldCreateStudentWhenCountIsOneBelowLimit() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "75991122334",
                                LocalDate.of(2004, 3, 18),
                                null,
                                null
                        )
                );

                long limit = customer.getPlan().getMaxStudents();

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(limit - 1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(studentRepository.save(student)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                Student result = assertDoesNotThrow(() -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertNotNull(result);

                verify(studentRepository, times(1)).countStudentsInThisCustomer(getCurrentTenant());
                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(studentRepository, times(1)).save(student);
            }
        }

        @Nested
        @DisplayName("cenários de criação do estudante focando na parte da integração com as matrículas nos cursos")
        class successEnrollmentCases {

            @BeforeEach
            void setUp() {
                when(studentRepository.save(student)).thenReturn(student);
            }

            @Test
            @DisplayName("deve criar o estudante sem matrícula quando o dto de InstiotutionRequest for null")
            void shouldCreateStudentWithoutEnrollmentsWhenInstitutionRequestIsNull() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "75991122334",
                                LocalDate.of(2004, 3, 18),
                                null,
                                null
                        )
                );

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                Student result = studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student value = studentArgCaptor.getValue();

                assertNotNull(result);

                assertTrue(value.getEnrollments().isEmpty());
                assertTrue(result.getEnrollments().isEmpty());

                verify(studentRepository, times(1)).save(any());
                verifyNoInteractions(institutionRepository, institutionCourseRepository, studentEnrollmentRepository);
            }

            @Test
            @DisplayName("deve realizar o vínculo da martrícula corretamente com todos os cursos informados quando são válidos")
            void shouldEnrollStudentInAllRequestedCoursesWhenCoursesAreValid() {
                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(any(), eq(getCurrentTenant())))
                        .thenReturn(Optional.of(new Institution()));

                when(institutionCourseRepository.findActiveByIdsAndInstitutionIgnoringTenant(eq(studentProfileDTO.studentAccept().studentInstitutionRequest().courseIds()), any(), any()))
                        .thenReturn(List.of(new InstitutionCourse()));
                when(studentEnrollmentRepository.existsPoolOfEnrollmentInInstitutionIgnoringTenant(any(), any())).thenReturn(false);

                Student result = studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student value = studentArgCaptor.getValue();

                assertFalse(value.getEnrollments().isEmpty());

                assertSame(value.getEnrollments(), result.getEnrollments());
                assertEquals(value.getEnrollments().size(), result.getEnrollments().size());
                assertTrue(value.getEnrollments().stream().allMatch(pool -> pool.getPoolOfEnrollment() != null));

                verify(studentRepository, times(1)).countStudentsInThisCustomer(getCurrentTenant());
                verify(studentRequestMapper, times(1)).toEntity(studentProfileDTO);

                verify(customerRepository, times(1)).findById(getCurrentTenant());

                verify(institutionRepository, times(1)).findActiveByIdAndCustomerIdIgnoringTenant(any(), eq(getCurrentTenant()));
                verify(institutionCourseRepository, times(1)).findActiveByIdsAndInstitutionIgnoringTenant(anyCollection(), any(), eq(getCurrentTenant()));
                verify(studentEnrollmentRepository, times(1)).existsPoolOfEnrollmentInInstitutionIgnoringTenant(any(), any());

                verify(customerRepository, never()).findRequireResponsibleForMinorById(getCurrentTenant());
            }

            @Test
            @DisplayName("deve remover os espaços da matrícula antes de checar duplicidade e vincular aos cursos")
            void shouldTrimPoolOfEnrollmentBeforeCheckingAndEnrolling() {
                UUID institutionId = UUID.randomUUID();
                Set<UUID> courseIds = Set.of(UUID.randomUUID());

                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "75991122334",
                                LocalDate.of(2004, 3, 18),
                                null,
                                new StudentInstitutionRequestDTO(institutionId, courseIds, "   2026100123   ")
                        )
                );

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(LocalDate.now());

                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(institutionId, getCurrentTenant()))
                        .thenReturn(Optional.of(new Institution()));
                when(institutionCourseRepository.findActiveByIdsAndInstitutionIgnoringTenant(courseIds, institutionId, getCurrentTenant()))
                        .thenReturn(List.of(new InstitutionCourse()));
                when(studentEnrollmentRepository.existsPoolOfEnrollmentInInstitutionIgnoringTenant(institutionId, "2026100123"))
                        .thenReturn(false);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student value = studentArgCaptor.getValue();

                // checagem de duplicidade com o valor sem espaços
                verify(studentEnrollmentRepository, times(1)).existsPoolOfEnrollmentInInstitutionIgnoringTenant(institutionId, "2026100123");

                // matrícula vinculada com o valor sem espaços
                assertFalse(value.getEnrollments().isEmpty());
                assertTrue(value.getEnrollments().stream().allMatch(enrollment -> "2026100123".equals(enrollment.getPoolOfEnrollment())));
            }
        }

        @Nested
        @DisplayName("cenários focandos na aplicação de regras do customer envolvendo o estudante menor de idade e o responsável")
        class successResponsibleRulesForMinorCases {

            @BeforeEach
            void setUp() {
                student.setBirthdate(LocalDate.of(2011, 3, 18));

                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO(
                                "Lucas",
                                "Almeida",
                                "39053344705",
                                "(71) 99999-0000",
                                LocalDate.of(2011, 3, 18),
                                null,
                                null
                        )
                );

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn(2L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                when(studentRepository.save(student)).thenReturn(student);

            }

            @Test
            @DisplayName("deve adicionar a data do 'withoutResponsibleSince' como hoje quando o estudante é menor e o customer requer responsável vinculado")
            void shouldSetWithoutResponsibleSinceToTodayWhenStudentIsMinorAndCustomerRequiresResponsible() {
                LocalDate today = LocalDate.of(2026, 12, 8);

                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);
                when(customerTimeService.today(getCurrentTenant())).thenReturn(today);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // verifica idade < 18
                assertTrue(Period.between(savedValue.getBirthdate(), today).getYears() < 18);

                assertEquals(today, savedValue.getWithoutResponsibleSince());
            }

            @Test
            @DisplayName("deve adicionar a data do 'withoutResponsibleSince' como hoje quando o estudante completar 18 amanhã")
            void shouldSetWithoutResponsibleSinceToTodayWhenStudentTurns18Tomorrow() {
                LocalDate today = LocalDate.now();

                LocalDate bdate = today.minusYears(18).plusDays(1);
                student.setBirthdate(bdate);
                
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);
                when(customerTimeService.today(getCurrentTenant())).thenReturn(today);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // verifica idade < 18
                assertTrue(Period.between(savedValue.getBirthdate(), today).getYears() < 18);

                assertEquals(today, savedValue.getWithoutResponsibleSince());
            }

            @Test
            @DisplayName("deve manter o campo 'withoutResponsibleSince' null quando o estudante é menor de idade, mas o customer não requer responsável vinculado")
            void shouldKeepWithoutResponsibleSinceNullWhenStudentIsMinorAndCustomerDoesNotRequireResponsible() {
                LocalDate today = LocalDate.of(2026, 12, 8);

                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(false);
                when(customerTimeService.today(getCurrentTenant())).thenReturn(today);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // verifica idade < 18
                assertTrue(Period.between(savedValue.getBirthdate(), today).getYears() < 18);

                assertNull(savedValue.getWithoutResponsibleSince());
            }

            @Test
            @DisplayName("deve manter o campo 'withoutResponsibleSince' null when student is adult")
            void shouldKeepWithoutResponsibleSinceNullWhenStudentIsAdult() {
                LocalDate today = LocalDate.of(2026, 12, 8);

                student.setBirthdate(LocalDate.of(2003, 2, 1));

                when(customerTimeService.today(getCurrentTenant())).thenReturn(today);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // verifica idade > 18
                assertTrue(Period.between(savedValue.getBirthdate(), today).getYears() >= 18);

                assertNull(savedValue.getWithoutResponsibleSince());

                verify(customerRepository, never()).findRequireResponsibleForMinorById(any());
            }

            @Test
            @DisplayName("deve manter o campo 'withoutResponsibleSince' null quando o estudante completa 18 hoje")
            void shouldKeepWithoutResponsibleSinceNullWhenStudentTurns18Today() {
                LocalDate today = LocalDate.now();

                LocalDate bdate = today.minusYears(18);
                student.setBirthdate(bdate);

                when(customerTimeService.today(getCurrentTenant())).thenReturn(today);

                studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // verifica idade >= 18
                assertTrue(Period.between(savedValue.getBirthdate(), today).getYears() >= 18);

                assertNull(savedValue.getWithoutResponsibleSince());

                verify(customerRepository, never()).findRequireResponsibleForMinorById(any());
            }
        }

        // failure cases
        @Nested
        @DisplayName("cenários de erro durante a criação básica do estudante, sem englobar a parte de apenas matrículas")
        class failureCases {

            @Test
            @DisplayName("deve lançar bad request quando o telefone já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyExists() {
                when(studentRepository.existsByTelephoneIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("O número de telefone informado já está vinculado a outra conta.", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, studentResponseMapper, studentRequestMapper);
            }

            @Test
            @DisplayName("deve lançar bad request quando o cpf já existe no sistema")
            void shouldThrowDuplicateResourceExceptionWhenCpfAlreadyExists() {
                when(studentRepository.existsByCpfIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("O número de CPF informado já está vinculado a outra conta.", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verify(studentRepository, never()).existsByUserAccountIdIgnoringTenant(any());

                verifyNoInteractions(customerRepository, studentResponseMapper, studentRequestMapper);
            }

            @Test
            @DisplayName("deve lançar bad request quando a conta já estiver vinculada a um perfil de estudante")
            void shouldThrowDuplicateResourceExceptionWhenUserAccountAlreadyHasStudentProfile() {
                when(studentRepository.existsByUserAccountIdIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Esta conta já está vinculada a um perfil de estudante.", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(customerRepository, studentResponseMapper, studentRequestMapper);
            }

            @Test
            @DisplayName("deve lançar unprocessable entity quando o limite de cadastro de estudantes for atingido")
            void shouldThrowEntityLimitExceededExceptionWhenLimitIsReached() {
                int maxStudentsPlan = customer.getPlan().getMaxStudents();

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn((long) maxStudentsPlan);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("O limite de cadastro para Estudantes no seu plano foi atingido. Para mais cadastros faça um upgrade ou personalize seu plano.", ex.getMessage());

                verify(customerRepository, times(1)).findById(any());
                verify(studentRepository, times(1)).countStudentsInThisCustomer(any());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(studentResponseMapper, studentRequestMapper);
            }

            @Test
            @DisplayName("deve lançar unprocessable entity quando o limite de cadastro de estudantes já estiver estourado")
            void shouldThrowEntityLimitExceededExceptionWhenCountExceedsLimit() {
                int maxStudentsPlan = customer.getPlan().getMaxStudents();

                when(studentRepository.countStudentsInThisCustomer(getCurrentTenant())).thenReturn((long) maxStudentsPlan + 1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("O limite de cadastro para Estudantes no seu plano foi atingido. Para mais cadastros faça um upgrade ou personalize seu plano.", ex.getMessage());

                verify(customerRepository, times(1)).findById(any());
                verify(studentRepository, times(1)).countStudentsInThisCustomer(any());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(studentResponseMapper, studentRequestMapper);
            }

            @Test
            @DisplayName("deve lançar not found quando o customer não for encontrado")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Customer não encontrado", ex.getMessage());

                verify(customerRepository, times(1)).findById(any());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(studentResponseMapper, studentRequestMapper);
            }
        }

        @Nested
        @DisplayName("cenários de erro durante a criação do estudante focando na parte da integração com as matrículas nos cursos")
        class failureEnrollmentCases {

            @BeforeEach
            void setUp() {
                when(customerRepository.findById(any())).thenReturn(Optional.of(customer));
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve lançar bad request quando os cursos forem nulos ou vazios")
            void shouldThrowDomainValidationExceptionWhenCourseIdsAreNullOrEmpty(Set<UUID> courseIds) {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO("Lucas", "Almeida",
                                "39053344705", "75991122334", LocalDate.of(2004, 3, 18),
                                null,
                                new StudentInstitutionRequestDTO(
                                        UUID.randomUUID(),
                                        courseIds,
                                        "2026100123"
                                )
                        )
                );

                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Os cursos informados não podem ser nulos ou inválidos", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(institutionRepository);
            }

            @Test
            @DisplayName("deve lançar not found quando a instituição informada não existir ou for inativa")
            void shouldThrowInstitutionNotFoundExceptionWhenInstitutionDoesNotExistOrIsInactive() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO("Lucas", "Almeida",
                                "39053344705", "75991122334", LocalDate.of(2004, 3, 18),
                                null,
                                new StudentInstitutionRequestDTO(
                                        UUID.randomUUID(),
                                        Set.of(UUID.randomUUID()),
                                        "2026100123"
                                )
                        )
                );

                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(any(), any())).thenReturn(Optional.empty());

                InstitutionNotFoundException ex = assertThrows(InstitutionNotFoundException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Instituição não encontrada ou inativa", ex.getMessage());

                verify(studentRepository, never()).save(any());
                verifyNoInteractions(institutionCourseRepository, studentEnrollmentRepository);

                verify(institutionRepository, times(1)).findActiveByIdAndCustomerIdIgnoringTenant(any(), any());
            }

            @Test
            @DisplayName("deve lançar bad request quando um ou mais cursos inseridos sejam inválidos")
            void shouldThrowDomainValidationExceptionWhenAnyCourseIsInvalid() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO("Lucas", "Almeida",
                                "39053344705", "75991122334", LocalDate.of(2004, 3, 18),
                                null,
                                new StudentInstitutionRequestDTO(
                                        UUID.randomUUID(),
                                        Set.of(UUID.randomUUID()),
                                        "2026100123"
                                )
                        )
                );

                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(any(), any())).thenReturn(Optional.of(new Institution()));
                when(institutionCourseRepository.findActiveByIdsAndInstitutionIgnoringTenant(anyCollection(), any(), any()))
                        .thenReturn(List.of(new InstitutionCourse(), new InstitutionCourse()));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Um ou mais cursos informados são inválidos para esta instituição", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(studentEnrollmentRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando o número de matrícula informado já existir na instituição ")
            void shouldThrowDuplicateResourceExceptionWhenPoolOfEnrollmentAlreadyExistsInInstitution() {
                studentProfileDTO = new StudentProfileDTO(
                        new StudentInvitationDTO(Set.of(Shift.MORNING)),
                        new StudentAcceptDTO("Lucas", "Almeida",
                                "39053344705", "75991122334", LocalDate.of(2004, 3, 18),
                                null,
                                new StudentInstitutionRequestDTO(
                                        UUID.randomUUID(),
                                        Set.of(UUID.randomUUID()),
                                        "2026100123"
                                )
                        )
                );

                when(studentRequestMapper.toEntity(studentProfileDTO)).thenReturn(student);
                when(institutionRepository.findActiveByIdAndCustomerIdIgnoringTenant(any(), any())).thenReturn(Optional.of(new Institution()));
                when(institutionCourseRepository.findActiveByIdsAndInstitutionIgnoringTenant(anyCollection(), any(), any()))
                        .thenReturn(List.of(new InstitutionCourse()));
                when(studentEnrollmentRepository.existsPoolOfEnrollmentInInstitutionIgnoringTenant(any(), any())).thenReturn(true);


                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.createForExistingAccount(userAccount, getCurrentTenant(), studentProfileDTO));

                assertEquals("Este número de matrícula já está em uso nesta instituição", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoMoreInteractions(studentEnrollmentRepository);
            }
        }


    }

    @Nested
    class addResponsibleAdult {
        ResponsibleAdultLinkRequestDTO responsibleLinkRequestDTO;

        @BeforeEach
        void setUp() {
            responsibleLinkRequestDTO = new ResponsibleAdultLinkRequestDTO(responsible.getId(), StudentRelationshipType.PARENT);
        }

        @Nested
        class successCases {

            @BeforeEach
            void setUp() {
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(customerRepository.findById(any())).thenReturn(Optional.of(customer));
                when(studentRepository.save(student)).thenReturn(student);
            }

            @Test
            @DisplayName("deve adicionar um responsável quando todas as regras forem atendidas")
            void shouldLinkResponsibleAdultWhenAllRulesAreSatisfied() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(any())).thenReturn(Optional.of(responsible));
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn(0L);

                studentService.addResponsibleAdult(responsibleLinkRequestDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                assertNotNull(savedValue);

                assertNotNull(savedValue.getResponsibleAdult());
                assertEquals(savedValue.getResponsibleAdult().getId(), responsible.getId());
                assertEquals(StudentRelationshipType.PARENT, savedValue.getStudentRelationshipType());
                assertNull(savedValue.getWithoutResponsibleSince());

                // verifica evento
                ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

                verify(eventPublisher, times(1)).publishEvent(captor.capture());

                assertInstanceOf(ResponsibleLinkChangedEvent.class, captor.getValue());

                ResponsibleLinkChangedEvent event = (ResponsibleLinkChangedEvent) captor.getValue();

                assertEquals(student.getId(), event.studentId());
                assertEquals(student.getCustomerId(), event.customerId());
            }

            @Test
            @DisplayName("deve limpar o campo 'withoutResponsibleSince' quando o vínculo for realizada com sucesso")
            void shouldClearWithoutResponsibleSinceWhenLinking() {
                student.setWithoutResponsibleSince(LocalDate.now().minusDays(20));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(any())).thenReturn(Optional.of(responsible));
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn(0L);

                studentService.addResponsibleAdult(responsibleLinkRequestDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                assertNotNull(savedValue);

                assertNull(savedValue.getWithoutResponsibleSince());
            }

            @Test
            @DisplayName("deve realizar o vínculo quando o candidato a ser o responsável completar 18 anos hoje")
            void shouldLinkWhenResponsibleAdultTurns18Today() {
                LocalDate today = LocalDate.of(2026, 12, 8);
                responsible.setBirthdate(today.minusYears(18));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn(0L);

                assertDoesNotThrow(() -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                assertEquals(responsible.getId(), savedValue.getResponsibleAdult().getId());
            }

            @Test
            @DisplayName("deve realizar o vínculo quando o responsável tem apenas mais um espaço disponível para vínculo com menor (count = limit - 1)")
            void shouldLinkWhenResponsibleAdultHasOneSlotLeft() {
                customer.setPlan(CustomerPlan.PRO);
                int maxResponsiblePerStudent = customer.getPlan().getMaxStudentsPerResponsible();

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(any())).thenReturn(Optional.of(responsible));
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn((long) maxResponsiblePerStudent - 1);

                studentService.addResponsibleAdult(responsibleLinkRequestDTO);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                assertNotNull(savedValue);

                assertNotNull(savedValue.getResponsibleAdult());
                assertEquals(savedValue.getResponsibleAdult().getId(), responsible.getId());
                assertEquals(StudentRelationshipType.PARENT, savedValue.getStudentRelationshipType());
                assertNull(savedValue.getWithoutResponsibleSince());

                // verifica evento
                ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

                verify(eventPublisher, times(1)).publishEvent(captor.capture());

                assertInstanceOf(ResponsibleLinkChangedEvent.class, captor.getValue());

                ResponsibleLinkChangedEvent event = (ResponsibleLinkChangedEvent) captor.getValue();

                assertEquals(student.getId(), event.studentId());
                assertEquals(student.getCustomerId(), event.customerId());

            }
        }
        
        @Nested
        class failureCases {

            @Test
            @DisplayName("deve propadar a exception de acesso negado quando o user não estiver autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(studentRepository, responsibleAdultRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar not found quando o estudante não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("Estudante não encontrado: " + studentEmail, ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, responsibleAdultRepository, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar conflit quando o estudante estiver inativo")
            void shouldThrowInactiveAccountExceptionWhenStudentIsInactive() {
                student.setStatus(GeneralStatus.INACTIVE);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("Estudante inativo no sistema: " + studentEmail, ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, responsibleAdultRepository, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante já possuir um responsável vinculado")
            void shouldThrowStudentAlreadyHasResponsibleAdultExceptionWhenStudentAlreadyHasOne() {
                student.setResponsibleAdult(responsible);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                StudentAlreadyHasResponsibleAdultException ex = assertThrows(StudentAlreadyHasResponsibleAdultException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O estudante já possui um responsável vinculado", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, responsibleAdultRepository, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar not found quando o responsável não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenResponsibleAdultNotFound() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("Responsável não encontrado pelo ID: " + responsible.getId(), ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar forbbiden quando o customer entre o estudante e o responsável for diferente")
            void shouldThrowCustomerMismatchExceptionWhenCustomersDiffer() {
                ResponsibleAdult responsibleWithDiffCustomer = new ResponsibleAdult(
                        UUID.randomUUID(),
                        new UserAccount(),
                        "Mariana",
                        "Almeida",
                        "52998224725",
                        "+5575988776655",
                        null,
                        ResponsibleAdultType.LEGAL_RESPONSIBLE,
                        null,
                        LocalDate.of(1980, 7, 22),
                        GeneralStatus.ACTIVE,
                        Instant.now().minus(30, ChronoUnit.DAYS),
                        Instant.now().minus(1, ChronoUnit.DAYS),
                        null
                );
                responsibleWithDiffCustomer.assignCustomer(UUID.randomUUID());

                ResponsibleAdultLinkRequestDTO dto = new ResponsibleAdultLinkRequestDTO(
                        responsibleWithDiffCustomer.getId(), StudentRelationshipType.PARENT);


                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsibleWithDiffCustomer.getId())).thenReturn(Optional.of(responsibleWithDiffCustomer));

                CustomerMismatchException ex = assertThrows(CustomerMismatchException.class, () -> studentService.addResponsibleAdult(dto));

                assertEquals("Divergência entre customer identificada entre as entidades.", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar conflit quando o responsável está inativo")
            void shouldThrowInactiveAccountExceptionWhenResponsibleAdultIsInactive() {
                responsible.setStatus(GeneralStatus.INACTIVE);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("Responsável inativo no sistema", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar bad request quando o responsável não tem data de nascimento definida")
            void shouldThrowIllegalStateExceptionWhenResponsibleAdultHasNoBirthdate() {
                responsible.setBirthdate(null);
                
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O responsável não possui data de nascimento cadastrada", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository, customerTimeService);
            }

            @Test
            @DisplayName("deve lançar bad request quando o estudante não tiver data de nascimento definida")
            void shouldThrowIllegalStateExceptionWhenStudentHasNoBirthdate() {
                student.setBirthdate(null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O estudante não possui data de nascimento cadastrada", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando o responsável tiver menos de 18 anos de idade")
            void shouldThrowUnderageResponsibleAdultExceptionWhenResponsibleAdultIsUnder18() {
                responsible.setBirthdate(LocalDate.of(2009, 2, 1));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O responsável deve ser maior de idade", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando o responsável faz 18 anos apenas no dia seguinte da requisição")
            void shouldThrowUnderageResponsibleAdultExceptionWhenResponsibleAdultTurns18Tomorrow() {
                responsible.setBirthdate(LocalDate.now().plusDays(1));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(customerTimeService.today()).thenReturn(LocalDate.now());

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O responsável deve ser maior de idade", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher, customerRepository);
            }

            @Test
            @DisplayName("deve lançar conflit quando o limite de vínculo com estudantes for atingido")
            void shouldThrowResponsibleAdultStudentLimitExceededExceptionWhenLimitIsReached() {
                int maxStudentsPerResponsible = customer.getPlan().getMaxStudentsPerResponsible();

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn((long) maxStudentsPerResponsible);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                ResponsibleAdultStudentLimitExceededException ex = assertThrows(ResponsibleAdultStudentLimitExceededException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O responsável atingiu a quantidade máxima de estudantes", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve lançar conflit quando o limite de vínculo com estudantes já foi excedido")
            void shouldThrowResponsibleAdultStudentLimitExceededExceptionWhenCountExceedsLimit() {
                int maxStudentsPerResponsible = customer.getPlan().getMaxStudentsPerResponsible();

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(responsibleAdultRepository.findById(responsible.getId())).thenReturn(Optional.of(responsible));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.countByResponsibleAdultId(responsible.getId())).thenReturn((long) maxStudentsPerResponsible + 1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                ResponsibleAdultStudentLimitExceededException ex = assertThrows(ResponsibleAdultStudentLimitExceededException.class, () -> studentService.addResponsibleAdult(responsibleLinkRequestDTO));

                assertEquals("O responsável atingiu a quantidade máxima de estudantes", ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher);
            }
        }

    }

    @Nested
    class updateCurrentStudent {
        StudentUpdateDTO dto;

        @BeforeEach
        void setUp() {
            dto = new StudentUpdateDTO(
                    "student.updated@email.com",
                    "novaSenha123",
                    "Lucas",
                    "Andrade",
                    "75998877665",
                    "39053344705",
                    new AddressUpdateDTO(
                            "Avenida Getúlio Vargas",
                            1020,
                            "Santa Mônica",
                            "Feira de Santana",
                            "44077015",
                            "Apto 302"
                    ),
                    new InstitutionUpdateDTO(
                            "Universidade Estadual de Feira de Santana",
                            InstitutionType.UNIVERSITY
                    ),
                    "2026100456",
                    LocalDate.of(2004, 03, 18)
            );
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve realizar o update do estudante quando os dados são válidos")
            void shouldUpdateStudentWhenDataIsValid() {
                String encodedPassword = "sds6$%aksdals";

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(passwordEncoder.encode(dto.password())).thenReturn(encodedPassword);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                StudentResponseDTO result = studentService.updateCurrentStudent(dto);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // telefone normalizado para E.164
                assertEquals("+5575998877665", savedValue.getTelephone());

                // retorna o que o mapper de resposta gerou a partir do estudante salvo
                assertSame(studentResponseDTO, result);

                verify(studentRequestMapper, times(1)).studentUpdateFromDTO(dto, student);
                verify(passwordEncoder, times(1)).encode(dto.password());
                verify(studentResponseMapper, times(1)).toDTO(student);
                verify(userAccountService, times(1)).changePassword(student.getUserAccount(), encodedPassword);
            }

            @Test
            @DisplayName("deve realizar o update do email quando o novo email não existir no sistema")
            void shouldUpdateEmailInUserAccountWhenNewEmailIsNotRegistered() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(userAccountRepository.existsByEmail(dto.email())).thenReturn(false);
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(passwordEncoder.encode(dto.password())).thenReturn("sds6$%aksdals");
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                assertDoesNotThrow(() -> studentService.updateCurrentStudent(dto));

                verify(userAccountRepository, times(1)).existsByEmail(dto.email());

                verify(studentRequestMapper, times(1)).studentUpdateFromDTO(dto, student);
                verify(studentRepository, times(1)).save(student);
            }

            @Test
            @DisplayName("não deve realizar a checagem de duplicidade de email quando o novo email for igual ao atual")
            void shouldNotCheckEmailDuplicityWhenEmailIsSameAsCurrent() {
                student.getUserAccount().setEmail(dto.email());

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(passwordEncoder.encode(dto.password())).thenReturn("sds6$%aksdals");
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(studentRepository, times(1)).save(student);
            }

            @Test
            @DisplayName("deve manter o email atual caso o campo de email chegue null ou vazio")
            void shouldKeepCurrentEmailWhenEmailIsNullOrBlank() {
                dto = new StudentUpdateDTO(null, null, null, null, null, null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                assertNotNull(student.getUserAccount().getEmail());

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(studentRepository, times(1)).save(student);

            }

            @Test
            @DisplayName("deve realizar o encode e update da senha quando ela for informada")
            void shouldEncodeAndPassToUpdatePasswordWhenPasswordIsProvided() {
                dto = new StudentUpdateDTO(null, "my_new_pass-123", null, null, null, null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(passwordEncoder.encode(dto.password())).thenReturn("sds6$%aksdals");
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(studentRepository, never()).existsByTelephoneIgnoringTenant(any());
                verify(passwordEncoder, times(1)).encode(any());
                verify(userAccountService, times(1)).changePassword(student.getUserAccount(), "sds6$%aksdals");
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("não deve mudar a senha quando ela for null ou vazia")
            void shouldNotChangePasswordWhenPasswordIsNullOrBlank(String password) {
                dto = new StudentUpdateDTO(null, password, null, null, null, null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(studentRepository, never()).existsByTelephoneIgnoringTenant(any());
                verify(passwordEncoder, never()).encode(any());
            }

            @Test
            @DisplayName("não deve checar a duplicidade do telefone quando o telefone informado (normalizado) for igual ao atual")
            void shouldNotCheckTelephoneDuplicityWhenNormalizedTelephoneIsSameAsCurrent() {
                dto = new StudentUpdateDTO(null, null, null, null, "(75) 99112-2334", null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(studentRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                assertEquals("+5575991122334", studentArgCaptor.getValue().getTelephone());
            }

            @Test
            @DisplayName("deve normalizar o telefone antes de realizar o save")
            void shouldNormalizeTelephoneBeforeSaving() {
                dto = new StudentUpdateDTO(null, null, null, null, "(12) 9 0000-1111", null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                assertEquals("+5512900001111", savedValue.getTelephone());

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(passwordEncoder, never()).encode(any());
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve pular a validação do telefone quando o campo for null ou vazio")
            void shouldSkipTelephoneValidationWhenTelephoneIsNullOrBlank(String telephone) {
                dto = new StudentUpdateDTO(null, null, null, null, telephone, null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                doNothing().when(studentRequestMapper).studentUpdateFromDTO(dto, student);
                when(studentRepository.save(student)).thenReturn(student);
                when(studentResponseMapper.toDTO(student)).thenReturn(studentResponseDTO);

                studentService.updateCurrentStudent(dto);

                verify(userAccountRepository, never()).existsByEmail(any());
                verify(passwordEncoder, never()).encode(any());
                verify(studentRepository, never()).existsByTelephoneIgnoringTenant(any());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve propagar a exception de acesso negado quando o user não estiver autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> studentService.updateCurrentStudent(dto));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(studentRepository, userAccountRepository, studentRequestMapper, passwordEncoder, studentResponseMapper);
            }

            @Test
            @DisplayName("deve lançar not found quando o estudante não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.updateCurrentStudent(dto));

                assertEquals("Estudante não encontrado, " + studentEmail, ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(userAccountRepository, studentRequestMapper, passwordEncoder, studentResponseMapper);

            }

            @Test
            @DisplayName("deve lançar bad request quando a conta for inativa")
            void shouldThrowInactiveAccountModificationExceptionWhenAccountIsInactive() {
                student.setStatus(GeneralStatus.INACTIVE);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                InactiveAccountModificationException ex = assertThrows(InactiveAccountModificationException.class, () -> studentService.updateCurrentStudent(dto));

                assertEquals("Não é possível modificar dados de uma conta inativa: " + studentEmail, ex.getMessage());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(userAccountRepository, studentRequestMapper, passwordEncoder, studentResponseMapper);

            }

            @Test
            @DisplayName("deve lançar bad request quando o email já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenEmailAlreadyRegistered() {
                dto = new StudentUpdateDTO("student@gmail.com", null, null, null, null, null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(userAccountRepository.existsByEmail("student@gmail.com")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.updateCurrentStudent(dto));

                assertEquals("O endereço de e-mail informado já está vinculado a outra conta.", ex.getMessage());

                verify(userAccountRepository, times(1)).existsByEmail("student@gmail.com");
                verify(studentRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(studentRequestMapper, passwordEncoder, studentResponseMapper);
            }

            @Test
            @DisplayName("deve lançar conflict quando o telefone (normalizado) já estiver em uso por outro usuário")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyRegistered() {
                dto = new StudentUpdateDTO(null, null, null, null, "(71) 99999-0000", null, null, null, null, null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(studentRepository.existsByTelephoneIgnoringTenant("+5571999990000")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.updateCurrentStudent(dto));

                assertEquals("O telefone informado já está vinculado a outra conta.", ex.getMessage());

                verify(studentRepository, times(1)).existsByTelephoneIgnoringTenant("+5571999990000");
                verify(studentRepository, never()).save(any());

                assertEquals("+5575991122334", student.getTelephone());

                verifyNoInteractions(userAccountRepository, studentRequestMapper, passwordEncoder, studentResponseMapper);
            }
        }



    }

    @Nested
    class removeResponsibleAdult {

        @BeforeEach
        void setUp() {
            student.setResponsibleAdult(responsible);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve remover o resonsável do estudante adulto sem problemas mesmo com a configuração de requerimento ligada")
            void shouldRemoveResponsibleAdultWhenStudentIsAdult() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.save(student)).thenReturn(student);

                studentService.removeResponsibleAdult();

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // garante que o estudante é maior de idade
                assertTrue(Period.between(student.getBirthdate(), LocalDate.now()).getYears() >= 18);

                assertNotNull(savedValue);

                assertNull(student.getResponsibleAdult());
                assertNotNull(savedValue.getWithoutResponsibleSince());

                ArgumentCaptor<Object> eventArgCaptor = ArgumentCaptor.forClass(Object.class);

                // evento
                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                ResponsibleLinkChangedEvent eventDTO = (ResponsibleLinkChangedEvent) eventArgCaptor.getValue();

                assertEquals(student.getId(), eventDTO.studentId());
                assertEquals(student.getCustomerId(), eventDTO.customerId());
            }

            @Test
            @DisplayName("deve remover o responsável quando o estudante é menor de idade e a configuração de requerimento não está ligada")
            void shouldRemoveResponsibleAdultWhenStudentIsMinorAndCustomerDoesNotRequireResponsible() {
                student.setBirthdate(LocalDate.of(2011, 9, 1));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(false);
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.save(student)).thenReturn(student);

                studentService.removeResponsibleAdult();

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // garante que o estudante é menor de idade
                assertTrue(Period.between(student.getBirthdate(), LocalDate.now()).getYears() < 18);

                assertNotNull(savedValue);

                assertNull(student.getResponsibleAdult());
                assertNotNull(savedValue.getWithoutResponsibleSince());

                ArgumentCaptor<Object> eventArgCaptor = ArgumentCaptor.forClass(Object.class);

                // evento
                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                ResponsibleLinkChangedEvent eventDTO = (ResponsibleLinkChangedEvent) eventArgCaptor.getValue();

                assertEquals(student.getId(), eventDTO.studentId());
                assertEquals(student.getCustomerId(), eventDTO.customerId());
            }

            @Test
            @DisplayName("deve remover o responsável quando o estudante fizer 18 hoje")
            void shouldRemoveResponsibleAdultWhenStudentTurns18Today() {
                student.setBirthdate(LocalDate.now().minusYears(18));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(studentRepository.save(student)).thenReturn(student);

                studentService.removeResponsibleAdult();

                verify(studentRepository, times(1)).save(studentArgCaptor.capture());
                Student savedValue = studentArgCaptor.getValue();

                // garante que o estudante é maior de idade
                assertTrue(Period.between(student.getBirthdate(), LocalDate.now()).getYears() >= 18);

                assertNotNull(savedValue);

                assertNull(student.getResponsibleAdult());
                assertNotNull(savedValue.getWithoutResponsibleSince());

                ArgumentCaptor<Object> eventArgCaptor = ArgumentCaptor.forClass(Object.class);

                // evento
                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                ResponsibleLinkChangedEvent eventDTO = (ResponsibleLinkChangedEvent) eventArgCaptor.getValue();

                assertEquals(student.getId(), eventDTO.studentId());
                assertEquals(student.getCustomerId(), eventDTO.customerId());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve propagar a exception de acesso negado quando o user não estiver autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> studentService.removeResponsibleAdult());

                assertEquals("Usuário não autenticado", ex.getMessage());

                // responsável não deve ser removido
                assertNotNull(student.getResponsibleAdult());

                verifyNoInteractions(studentRepository, customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar not found quando o estudante não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.removeResponsibleAdult());

                assertEquals("Estudante não encontrado, " + studentEmail, ex.getMessage());

                // responsável não deve ser removido
                assertNotNull(student.getResponsibleAdult());

                verify(studentRepository, never()).save(any());

                verifyNoMoreInteractions(studentRepository);

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar conflit quando o estudante estiver inativo")
            void shouldThrowInactiveAccountExceptionWhenStudentIsInactive() {
                student.setStatus(GeneralStatus.INACTIVE);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> studentService.removeResponsibleAdult());

                assertEquals("Estudante inativo no sistema: " + studentEmail, ex.getMessage());

                assertNotNull(student.getResponsibleAdult());
                assertNull(student.getWithoutResponsibleSince());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o estudante não tiver responsável vinculado")
            void shouldThrowExceptionWhenStudentHasNoResponsibleAdult() {
                student.setResponsibleAdult(null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> studentService.removeResponsibleAdult());

                assertEquals("Você não possui nenhum responsável vinculado", ex.getMessage());

                assertNull(student.getResponsibleAdult());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar bad request quando o estudante não tiver data de nascimento definida")
            void shouldThrowBusinessRuleExceptionWhenStudentHasNoBirthdate() {
                student.setBirthdate(null);

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> studentService.removeResponsibleAdult());

                assertEquals("Você não possui data de nascimento definida, não é possível prosseguir", ex.getMessage());

                // o vínculo com o responsável deve permanecer intacto
                assertNotNull(student.getResponsibleAdult());
                assertNull(student.getWithoutResponsibleSince());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(customerRepository, customerTimeService, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar conflit quando o menor e o customer requerirem um responsável vinculado")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenMinorAndCustomerRequiresResponsible() {
                student.setBirthdate(LocalDate.of(2009, 2, 3));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(LocalDate.now());
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(
                        MinorStudentResponsibleAdultTransferRequiredException.class,
                        () -> studentService.removeResponsibleAdult());

                assertEquals("Estudante menor de idade necessita de um responsável vinculado", ex.getMessage());

                // estudante precisa ser menor de idade
                assertTrue(Period.between(student.getBirthdate(), LocalDate.now()).getYears() < 18);

                // relacionamento deve permanecer
                assertNotNull(student.getResponsibleAdult());
                assertNull(student.getWithoutResponsibleSince());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve lançar conflit quando o estudante completar 18 anos apenas amanhã e o customer requerir um responsável vinculado")
            void shouldThrowMinorStudentResponsibleAdultTransferRequiredExceptionWhenStudentTurns18Tomorrow() {
                LocalDate today = LocalDate.of(2026, 12, 9);

                // completa 18 anos amanhã -> ainda tem 17 hoje
                student.setBirthdate(today.minusYears(18).plusDays(1));

                when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
                when(customerTimeService.today()).thenReturn(today);
                when(customerRepository.findRequireResponsibleForMinorById(getCurrentTenant())).thenReturn(true);

                MinorStudentResponsibleAdultTransferRequiredException ex = assertThrows(
                        MinorStudentResponsibleAdultTransferRequiredException.class,
                        () -> studentService.removeResponsibleAdult());

                assertEquals("Estudante menor de idade necessita de um responsável vinculado", ex.getMessage());

                // garante que o estudante ainda tem 17 anos no dia de hoje
                assertEquals(17, Period.between(student.getBirthdate(), today).getYears());

                // relacionamento deve permanecer
                assertNotNull(student.getResponsibleAdult());
                assertNull(student.getWithoutResponsibleSince());

                verify(studentRepository, never()).save(any());

                verifyNoInteractions(eventPublisher);
            }

            
        }
    }

    @Nested
    class updateStudentStatus {

        @Test
        void shouldDeactivateStudentWhenCurrentlyActive() {
            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
            when(studentRepository.save(student)).thenReturn(student);

            studentService.updateStudentStatus(GeneralStatus.INACTIVE);

            verify(studentRepository, times(1)).save(studentArgCaptor.capture());
            Student savedValue = studentArgCaptor.getValue();

            assertNotNull(savedValue);

            assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());
        }

        @Test
        void shouldActivateStudentWhenCurrentlyInactive() {
            student.setStatus(GeneralStatus.INACTIVE);

            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));
            when(studentRepository.save(student)).thenReturn(student);

            studentService.updateStudentStatus(GeneralStatus.ACTIVE);

            verify(studentRepository, times(1)).save(studentArgCaptor.capture());
            Student savedValue = studentArgCaptor.getValue();

            assertNotNull(savedValue);

            assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());
        }

        @ParameterizedTest
        @EnumSource(GeneralStatus.class)
        void shouldThrowDuplicateResourceExceptionWhenStatusIsAlreadyTheSame(GeneralStatus duplicatedStatus) {
            student.setStatus(duplicatedStatus);

            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.of(student));

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> studentService.updateStudentStatus(duplicatedStatus));

            assertEquals("Estudante já com o status " + duplicatedStatus, ex.getMessage());

            verify(studentRepository, never()).save(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenStudentNotFound() {
            when(studentRepository.findByEmail(studentEmail)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> studentService.updateStudentStatus(GeneralStatus.INACTIVE));

            assertEquals("Estudante não encontrado para o email: " + studentEmail, ex.getMessage());

            verify(studentRepository, never()).save(any());
        }

        @Test
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> studentService.updateStudentStatus(GeneralStatus.INACTIVE));

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(studentRepository);
        }
    }
}