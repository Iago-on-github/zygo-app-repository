package com.travel_system.backend_app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/*
 * cliente HTTP da API de management do RabbitMQ
 *
 * criado uma única vez (bean) e reutilizado: url base, autenticação e timeouts ficam centralizados aqui
 * o usuário usado deve existir no backend interno do RabbitMQ (auth_backends.1 = internal)
 * */
@Configuration
public class RabbitMqManagementClientConfig {

    @Bean("rabbitMqManagementRestClient")
    public RestClient rabbitMqManagementRestClient(
            @Value("${rabbitmq.management.base-url}") String baseUrl,
            @Value("${rabbitmq.management.username}") String username,
            @Value("${rabbitmq.management.password}") String password,
            @Value("${rabbitmq.management.connect-timeout:2s}") Duration connectTimeout,
            @Value("${rabbitmq.management.read-timeout:5s}") Duration readTimeout) {

        // timeout de conexão: quanto tempo esperar para abrir a conexão TCP com o broker
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();

        // timeout de leitura: quanto tempo esperar pela resposta depois de enviar a requisição
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                // basic auth em todas as requisições deste cliente
                .defaultHeaders(headers -> headers.setBasicAuth(username, password))
                .build();
    }
}