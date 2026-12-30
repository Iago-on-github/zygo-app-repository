package com.travel_system.backend_app.integration.cache;

import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.utils.CustomerZoneCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig
class CustomerZoneCacheTest {

    @Configuration
    @EnableCaching
    static class Config {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("timezones");
        }

        @Bean
        CustomerZoneCache customerZoneCache(CustomerRepository repo) {
            return new CustomerZoneCache(repo);
        }
    }

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();

        Objects.requireNonNull(cacheManager.getCache("timezones")).clear();
    }

    @MockitoBean
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerZoneCache customerZoneCache;
    @Autowired
    private CacheManager cacheManager;

    private UUID customerId;

    @Test
    @DisplayName("deve fazer a query do repositório apenas uma vez para o mesmo customer")
    void shouldQueryRepositoryOnlyOnceForSameCustomer() {
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));

        customerZoneCache.getZoneId(customerId);
        customerZoneCache.getZoneId(customerId);

        // deve chamar apenas uma vez, ja que tem o mesmo valor
        verify(customerRepository, times(1)).findById(customerId);
    }

    @Test
    @DisplayName("deve separar os caches para cada customer")
    void shouldCacheSeparatelyForEachCustomer() {
        UUID customerIdDif = UUID.randomUUID();

        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(customerRepository.findById(customerIdDif)).thenReturn(Optional.of(new Customer()));

        customerZoneCache.getZoneId(customerId);
        customerZoneCache.getZoneId(customerIdDif);

        verify(customerRepository, times(1)).findById(customerId);
        verify(customerRepository, times(1)).findById(customerIdDif);
    }

    @Test
    @DisplayName("deve consultar novamente depois do evict")
    void shouldQueryAgainAfterEvict() {
        Customer customer = new Customer();
        customer.setTimeZone("America/Bahia");

        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

        String firstZoneId = customerZoneCache.getZoneId(customerId);
        assertEquals(firstZoneId, customer.getTimeZone());

        customerZoneCache.evict(customerId);

        // simulação deq o timezone mudou após o evict, deve devolve-lo
        customer.setTimeZone("America/Sao_Paulo");

        String secondZoneId = customerZoneCache.getZoneId(customerId);
        assertEquals(secondZoneId, customer.getTimeZone());
        
        verify(customerRepository, times(2)).findById(customerId);
    }

    @Test
    @DisplayName("deve garantir que o evict bate somente no customer correto")
    void shouldEvictOnlyGivenCustomer() {
        UUID customerIdDif = UUID.randomUUID();

        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(customerRepository.findById(customerIdDif)).thenReturn(Optional.of(new Customer()));

        // os dois precisam estar no cache antes do evict
        customerZoneCache.getZoneId(customerId);
        customerZoneCache.getZoneId(customerIdDif);

        customerZoneCache.evict(customerId);

        customerZoneCache.getZoneId(customerId);
        customerZoneCache.getZoneId(customerIdDif);

        // com o evict, precisa consultar o banco novamente
        verify(customerRepository, times(2)).findById(customerId);

        // o outro customer continua no cache
        verify(customerRepository, times(1)).findById(customerIdDif);
    }

    @Test
    @DisplayName("não deve armazenar cache quando o customer não for encontrado")
    void shouldNotCacheWhenCustomerIsNotFound() {
        when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

        assertThrows(CustomerNotFoundException.class, () -> customerZoneCache.getZoneId(customerId));

        assertNull(Objects.requireNonNull(cacheManager.getCache("timezones")).get(customerId));

        verify(customerRepository, times(1)).findById(customerId);
    }


    @Test
    @DisplayName("deve lançar exception quando o id do customer for null, sem consultar o banco")
    void shouldThrowWhenCustomerIdIsNull() {
        // o Spring não aceita key null no cache e barra antes de entrar no método
        assertThrows(IllegalArgumentException.class, () -> customerZoneCache.getZoneId(null));

        verifyNoInteractions(customerRepository);
    }
}