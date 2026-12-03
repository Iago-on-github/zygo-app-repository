package com.travel_system.backend_app.config;

import org.apache.http.HttpHeaders;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(SmsProperties.class)
public class SmsProviderConfig {

    private final SmsProperties smsProperties;

    public SmsProviderConfig(SmsProperties smsProperties) {
        this.smsProperties = smsProperties;
    }

    @Bean
    public RestClient infobipRestClient() {
        return RestClient.builder()
                .baseUrl(smsProperties.getBaseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "App " + smsProperties.getApiKey())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
