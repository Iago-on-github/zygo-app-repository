package com.travel_system.backend_app.service;

import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.utils.CustomerZoneCache;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.ValueSources;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerTimeServiceTest {

    private CustomerTimeService customerTimeService;

    @Mock
    private CustomerZoneCache customerZoneCache;

    private Clock clock;

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Sao_Paulo");
    
    Customer customer = new Customer();
    
    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-01-15T02:00:00Z"), ZoneOffset.UTC);

        customerTimeService = new CustomerTimeService(customerZoneCache, clock);
    }

    @Nested
    class resolveZone {

        @ParameterizedTest
        @NullAndEmptySource
        @DisplayName("deve retornar a zona padrão quando o retorno da Zone é null ou vazio")
        void shouldReturnDefaultZoneWhenZoneIsNullOrBlank(String invalidZone) {
            ZoneId zoneId = customerTimeService.resolveZone(invalidZone);
            
            assertEquals(DEFAULT_ZONE, zoneId);
        }

        @Test
        @DisplayName("deve retornar a zone quando ela for válida")
        void shouldReturnZoneWhenValid() {
            String newValidZone = "America/Bahia";

            ZoneId zone = ZoneId.of(newValidZone);

            ZoneId zoneId = customerTimeService.resolveZone(newValidZone);

            assertEquals(zone, zoneId);
        }

        @Test
        @DisplayName("deve retornar a zona padrão quando a zona for inválida")
        void shouldReturnDefaultZoneWhenZoneIsInvalid() {
            String invalidZone = "Americaa/Bahia";

            ZoneId zoneId = customerTimeService.resolveZone(invalidZone);

            assertEquals(DEFAULT_ZONE, zoneId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"UTC", "-03:00"})
        @DisplayName("deve aceitar o offset e o UTC da zona quando válido")
        void shouldAcceptOffsetAndUtcZones(String validZone) {
            ZoneId zoneId = customerTimeService.resolveZone(validZone);

            assertEquals(ZoneId.of(validZone), zoneId);
        }
    }

    @Nested
    class zoneOfWithCustomer {

        @Test
        @DisplayName("deve usar o timezone do customer, e o cache não deve ser chamado")
        void shouldUseCustomerTimeZone() {
            customer.setTimeZone("America/Bahia");

            ZoneId zoneId = customerTimeService.zoneOf(customer);
            
            assertEquals(ZoneId.of(customer.getTimeZone()), zoneId);
            
            verifyNoInteractions(customerZoneCache);
        }

        @Test
        void shouldReturnDefaultZoneWhenCustomerTimeZoneIsNull() {
            customer.setTimeZone(null);

            ZoneId zoneId = customerTimeService.zoneOf(customer);

            assertEquals(DEFAULT_ZONE, zoneId);

            verifyNoInteractions(customerZoneCache);
        }

        @Test
        void shouldReturnDefaultZoneWhenCustomerTimeZoneIsInvalid() {
            customer.setTimeZone("Americaa/bahia");

            ZoneId zoneId = customerTimeService.zoneOf(customer);

            assertEquals(DEFAULT_ZONE, zoneId);

            verifyNoInteractions(customerZoneCache);
        }
    }

    @Nested
    class zoneOfWithUUID {

        @Test
        @DisplayName("deve resolver a zone a partir do cache")
        void shouldResolveZoneFromCache() {
            UUID customerId = UUID.randomUUID();
            String zoneCache = "America/Bahia";
            
            when(customerZoneCache.getZoneId(customerId)).thenReturn(zoneCache);

            ZoneId zoneId = customerTimeService.zoneOf(customerId);
            
            assertEquals(ZoneId.of(zoneCache), zoneId);
            
            verify(customerZoneCache, times(1)).getZoneId(customerId);
            
        }

        @Test
        @DisplayName("deve retornar a zona padrão quando o cache retornar null")
        void shouldReturnDefaultZoneWhenCacheReturnsNull() {
            UUID customerId = UUID.randomUUID();

            when(customerZoneCache.getZoneId(customerId)).thenReturn(null);

            ZoneId zoneId = customerTimeService.zoneOf(customerId);

            assertEquals(DEFAULT_ZONE, zoneId);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        @DisplayName("deve retornar a zona padrão quando o cache retornar uma zona inválida")
        void shouldReturnDefaultZoneWhenCacheReturnsInvalidZone() {
            UUID customerId = UUID.randomUUID();
            String invalidZone = "Americaa/Bahia";

            when(customerZoneCache.getZoneId(customerId)).thenReturn(invalidZone);

            ZoneId zoneId = customerTimeService.zoneOf(customerId);

            assertEquals(DEFAULT_ZONE, zoneId);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

    }

    @Nested
    class today {

        private UUID customerId;

        @BeforeEach
        void setUp() {
            customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);
        }

        @AfterEach
        void tearDown() {
            TenantContext.removeCurrentTenant();
        }

        @Test
        @DisplayName("deve retornar a data de hoje no fuso do customer da requisição atual")
        void shouldReturnTodayInCurrentTenantZone() {
            when(customerZoneCache.getZoneId(customerId)).thenReturn("America/Bahia");

            LocalDate today = customerTimeService.today();

            assertEquals(LocalDate.of(2026, 1, 14), today);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        void shouldReturnTodayForCustomerEntity() {
            customer.setTimeZone("America/Bahia");

            LocalDate today = customerTimeService.today(customer);

            assertEquals(LocalDate.of(2026, 1, 14), today);

            verifyNoInteractions(customerZoneCache);
        }

        @Test
        void shouldReturnTodayForCustomerId() {
            when(customerZoneCache.getZoneId(customerId)).thenReturn("Asia/Tokyo");

            LocalDate today = customerTimeService.today(customerId);

            // em Tóquio já é dia 15 (na zona padrão ainda seria dia 14)
            assertEquals(LocalDate.of(2026, 1, 15), today);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        @DisplayName("deve retornar datas diferentes para fusos diferentes no mesmo instante")
        void shouldReturnDifferentDatesForDifferentZonesAtSameInstant() {
            Customer bahiaCustomer = new Customer();
            bahiaCustomer.setTimeZone("America/Bahia");

            Customer tokyoCustomer = new Customer();
            tokyoCustomer.setTimeZone("Asia/Tokyo");

            LocalDate bahiaToday = customerTimeService.today(bahiaCustomer);
            LocalDate tokyoToday = customerTimeService.today(tokyoCustomer);

            // 02:00 UTC do dia 15: 23:00 do dia 14 na Bahia e 11:00 do dia 15 em Tóquio
            assertEquals(LocalDate.of(2026, 1, 14), bahiaToday);
            assertEquals(LocalDate.of(2026, 1, 15), tokyoToday);

            verifyNoInteractions(customerZoneCache);
        }
    }

    @Nested
    class now {

        private UUID customerId;

        @BeforeEach
        void setUp() {
            customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);
        }

        @AfterEach
        void tearDown() {
            TenantContext.removeCurrentTenant();
        }

        @Test
        @DisplayName("deve retornar a data e hora atuais no fuso do customer da requisição atual")
        void shouldReturnNowInCurrentTenantZone() {
            when(customerZoneCache.getZoneId(customerId)).thenReturn("Asia/Tokyo");

            ZonedDateTime now = customerTimeService.now();

            // 02:00 UTC = 11:00 em Tóquio
            assertEquals(ZonedDateTime.of(2026, 1, 15, 11, 0, 0, 0, ZoneId.of("Asia/Tokyo")), now);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        @DisplayName("deve retornar a data e hora atuais no fuso do customer informado, sem chamar o cache")
        void shouldReturnNowInCustomerZone() {
            customer.setTimeZone("Asia/Tokyo");

            ZonedDateTime now = customerTimeService.now(customer);

            // 02:00 UTC = 11:00 em Tóquio
            assertEquals(ZonedDateTime.of(2026, 1, 15, 11, 0, 0, 0, ZoneId.of("Asia/Tokyo")), now);

            verifyNoInteractions(customerZoneCache);
        }

        @Test
        @DisplayName("deve representar o mesmo instante independente do fuso")
        void shouldRepresentSameInstantRegardlessOfZone() {
            Customer bahiaCustomer = new Customer();
            bahiaCustomer.setTimeZone("America/Bahia");

            Customer tokyoCustomer = new Customer();
            tokyoCustomer.setTimeZone("Asia/Tokyo");

            ZonedDateTime bahiaNow = customerTimeService.now(bahiaCustomer);
            ZonedDateTime tokyoNow = customerTimeService.now(tokyoCustomer);

            // o horário local muda, mas o instante é o mesmo
            assertNotEquals(bahiaNow.toLocalDateTime(), tokyoNow.toLocalDateTime());

            assertEquals(clock.instant(), bahiaNow.toInstant());
            assertEquals(clock.instant(), tokyoNow.toInstant());
        }
    }

    @Nested
    class instant {

        @Test
        @DisplayName("deve retornar o instante atual do clock")
        void shouldReturnClockInstant() {
            Instant instant = customerTimeService.instant();

            assertEquals(Instant.parse("2026-01-15T02:00:00Z"), instant);
        }

        @Test
        @DisplayName("deve retornar o instante mesmo sem tenant na requisição, sem consultar o fuso")
        void shouldNotDependOnTenant() {
            // garante que não há tenant na thread
            TenantContext.removeCurrentTenant();

            Instant instant = customerTimeService.instant();

            assertEquals(clock.instant(), instant);

            verifyNoInteractions(customerZoneCache);
        }
    }
    
    @Nested
    class startOfDay {

        private UUID customerId;

        @BeforeEach
        void setUp() {
            customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);
        }

        @AfterEach
        void tearDown() {
            TenantContext.removeCurrentTenant();
        }

        @Test
        @DisplayName("deve retornar o início do dia no fuso do customer da requisição atual")
        void shouldReturnStartOfDayInCurrentTenantZone() {
            when(customerZoneCache.getZoneId(customerId)).thenReturn("Asia/Tokyo");

            Instant startOfDay = customerTimeService.startOfDay(LocalDate.of(2026, 1, 15));

            // 00:00 do dia 15 em Tóquio (+09:00) = 15:00 UTC do dia 14
            assertEquals(Instant.parse("2026-01-14T15:00:00Z"), startOfDay);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        @DisplayName("deve retornar o início do dia no fuso do customer informado, sem chamar o cache")
        void shouldReturnStartOfDayInCustomerZone() {
            customer.setTimeZone("Asia/Tokyo");

            Instant startOfDay = customerTimeService.startOfDay(customer, LocalDate.of(2026, 1, 15));

            // 00:00 do dia 15 em Tóquio (+09:00) = 15:00 UTC do dia 14
            assertEquals(Instant.parse("2026-01-14T15:00:00Z"), startOfDay);

            verifyNoInteractions(customerZoneCache);
        }

        @Test
        @DisplayName("deve retornar o primeiro horário válido quando a meia-noite não existir por causa do horário de verão")
        void shouldHandleDayWithoutMidnightDueToDaylightSaving() {
            customer.setTimeZone("America/Sao_Paulo");

            // início do horário de verão: o relógio pulou de 00:00 para 01:00
            Instant startOfDay = customerTimeService.startOfDay(customer, LocalDate.of(2018, 11, 4));

            // 01:00 em São Paulo (-02:00) = 03:00 UTC
            assertEquals(Instant.parse("2018-11-04T03:00:00Z"), startOfDay);
            assertEquals(LocalTime.of(1, 0), startOfDay.atZone(DEFAULT_ZONE).toLocalTime());
        }
    }

    @Nested
    class toLocalDate {

        private UUID customerId;

        @BeforeEach
        void setUp() {
            customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);
        }

        @AfterEach
        void tearDown() {
            TenantContext.removeCurrentTenant();
        }

        @Test
        @DisplayName("deve converter o instante para a data local no fuso do customer da requisição atual")
        void shouldConvertInstantToLocalDateInCurrentTenantZone() {
            when(customerZoneCache.getZoneId(customerId)).thenReturn("Asia/Tokyo");

            LocalDate localDate = customerTimeService.toLocalDate(Instant.parse("2026-01-14T20:00:00Z"));

            // 20:00 UTC do dia 14 = 05:00 do dia 15 em Tóquio
            assertEquals(LocalDate.of(2026, 1, 15), localDate);

            verify(customerZoneCache, times(1)).getZoneId(customerId);
        }

        @Test
        @DisplayName("deve converter o instante para a data local no fuso do customer informado, sem chamar o cache")
        void shouldConvertInstantToLocalDateInCustomerZone() {
            customer.setTimeZone("Asia/Tokyo");

            LocalDate localDate = customerTimeService.toLocalDate(customer, Instant.parse("2026-01-14T20:00:00Z"));

            // 20:00 UTC do dia 14 = 05:00 do dia 15 em Tóquio
            assertEquals(LocalDate.of(2026, 1, 15), localDate);

            verifyNoInteractions(customerZoneCache);
        }

        @Test
        @DisplayName("deve converter a meia-noite local exata para o dia que está começando")
        void shouldConvertExactMidnightLocalToSameDay() {
            customer.setTimeZone("Asia/Tokyo");

            // 00:00 do dia 15 em Tóquio (+09:00) = 15:00 UTC do dia 14
            Instant midnight = Instant.parse("2026-01-14T15:00:00Z");

            assertEquals(LocalDate.of(2026, 1, 15), customerTimeService.toLocalDate(customer, midnight));

            // um instante antes ainda é o dia anterior
            assertEquals(LocalDate.of(2026, 1, 14), customerTimeService.toLocalDate(customer, midnight.minusNanos(1)));
        }
    }
    
}