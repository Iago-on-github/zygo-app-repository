package com.travel_system.backend_app.config;

import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.RefreshTokenRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.security.JwtAuthenticationFilter;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.security.UserActivityFilter;
import com.travel_system.backend_app.service.UserActivityService;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.util.Arrays;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserActivityService userActivityService;

    public SecurityConfig(JwtTokenProvider jwtTokenProvider, UserActivityService userActivityService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userActivityService = userActivityService;
    }

    final String ROLE_ADMIN = "ADMIN";
    final String ROLE_PLATFORM_ADMIN = "PLATFORM_ADMIN";
    final String ROLE_DRIVER = "DRIVER";
    final String ROLE_USER = "USER";
    final String ROLE_RESPONSIBLE_ADULT = "RESPONSIBLE_ADULT";

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, UserProfileResolver userProfileResolver, CustomerRepository customerRepository, UserAccountRepository userAccountRepository, RefreshTokenRepository refreshTokenRepository, HandlerExceptionResolver handlerExceptionResolver) {
        return new JwtAuthenticationFilter(jwtTokenProvider, userProfileResolver, refreshTokenRepository, customerRepository, userAccountRepository, handlerExceptionResolver);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http.cors(cors ->
                cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

        .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll(); // error path
                    configurePermitAllEndpoints(auth);
                    configureDriverEndpoints(auth);
                    configureStudentEndpoints(auth);
                    configureTravelEndpoints(auth);
                    configureTravelTrackingEndpoints(auth);
                    configureStudentRouteStopEndpoints(auth);
                    configureRouteStopAssignmentEndpoints(auth);
                    configureRouteStopEndpoints(auth);
                    configureStandardRouteEndpoints(auth);
                    configureCustomersEndpoints(auth);
                    configureAdminsEndpoints(auth);
                    configureResponsibleAdultsEndpoints(auth);
                    configurePlatformAdministratorEndpoints(auth);
                    configureSetupAuthenticationEndpoints(auth);
                    configureSensitiveOperationEndpoints(auth);
                    configureCitiesEndpoints(auth);
                    configureAnyRequireAuthEndpoints(auth);
                })

                // tratamento de exceptions do spring security
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(
        (request,
                        response,
                        authException) ->
                                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, authException.getMessage())))


                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)

                // registro de atividade
                // nao roda na rota de refresh e nem nas rotas do rabbitmq
                .addFilterAfter(new UserActivityFilter(userActivityService), JwtAuthenticationFilter.class);

        return http.build();
    }

    /*
    * configuração cors
    * */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList("*"));
        configuration.setAllowedMethods(Arrays.asList("*"));
        configuration.setAllowedHeaders(Arrays.asList("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    // temporário para o swagger doc
    @Bean
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring().requestMatchers(
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html"
        );
    }

    private void configureTravelEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth
                .requestMatchers("/v1/travel/{travelId}/join").hasRole(ROLE_USER)
                .requestMatchers("/v1/travel/{travelId}/leave").hasRole(ROLE_USER)
                .requestMatchers("/v1/travel/activeTrips").hasRole(ROLE_USER)

                .requestMatchers("/v1/travel/**").hasRole(ROLE_DRIVER);
    }

    private void configureTravelTrackingEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/tracking/travels/{travelId}/student/{studentTravelId}/locations").hasAnyRole(ROLE_USER);
        auth.requestMatchers("/v1/tracking/travels/{travelId}/location").hasAnyRole(ROLE_USER);
        auth.requestMatchers("/v1/tracking/travels/{travelId}/history").hasAnyRole(ROLE_USER);
    }

    private void configurePermitAllEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth
                .requestMatchers("/v1/auth/**").permitAll() // endpoints de login
                .requestMatchers("/v1/messaging/auth/**").permitAll() // servidor externo do rabbitmq
                .requestMatchers("/api/private-test/**").permitAll() // testes
                .requestMatchers("/actuator/**").permitAll();
    }

    private void configureAdminsEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/admins/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
//        auth.requestMatchers("/v1/admins/**").permitAll();
    }

    private void configureResponsibleAdultsEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/responsibles/create").permitAll();

        auth.requestMatchers("/v1/responsibles/students/*").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/me").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/update").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/status").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/student/add").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/*/transfer/*").hasRole(ROLE_RESPONSIBLE_ADULT);
        auth.requestMatchers("/v1/responsibles/student/*/remove").hasRole(ROLE_RESPONSIBLE_ADULT);

        auth.requestMatchers("/v1/responsibles/**").hasAnyRole(ROLE_PLATFORM_ADMIN, ROLE_ADMIN);
    }

    private void configureDriverEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.POST, "/v1/drivers").permitAll();

        auth.requestMatchers("/v1/drivers/me").hasAnyRole(ROLE_DRIVER);
        auth.requestMatchers("/v1/drivers/delete").hasAnyRole(ROLE_DRIVER);
        auth.requestMatchers("/v1/drivers/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
    }

    private void configureStudentEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
/*        auth.requestMatchers(HttpMethod.POST, "/v1/students/new").permitAll();

        auth.requestMatchers("/v1/students/me").hasAnyRole(ROLE_USER, ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
        auth.requestMatchers("/v1/students/add/responsible").hasAnyRole(ROLE_USER, ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
        auth.requestMatchers("/v1/students/remove/responsible").hasAnyRole(ROLE_USER, ROLE_ADMIN, ROLE_PLATFORM_ADMIN);*/
//        auth.requestMatchers("/v1/students/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
        auth.requestMatchers("/v1/students/**").permitAll();
    }

    private void configureCustomersEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/customers/**").hasAnyRole(ROLE_PLATFORM_ADMIN);
//        auth.requestMatchers("/v1/customers/**").permitAll();
    }

    private void configureStandardRouteEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.GET, "/v1/standard-route/all").hasAnyRole(ROLE_USER);
        auth.requestMatchers(HttpMethod.GET,"/v1/standard-route/*").hasAnyRole(ROLE_USER);
        auth.requestMatchers(HttpMethod.GET,"/v1/standard-route/*/route-stops").hasAnyRole(ROLE_USER);

        auth.requestMatchers("/v1/standard-route/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
    }

    private void configureRouteStopEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.GET, "/v1/route-stops/*").hasRole(ROLE_USER);

        auth.requestMatchers(HttpMethod.GET, "/v1/route-stops/*/route").hasRole(ROLE_USER);

        auth.requestMatchers("/v1/route-stops/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
    }

    private void configureRouteStopAssignmentEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/route-assignment/**").hasAnyRole(ROLE_ADMIN, ROLE_PLATFORM_ADMIN);
    }

    private void configureStudentRouteStopEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/route-stop-students/**").hasAnyRole(ROLE_USER);
    }

    private void configurePlatformAdministratorEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth
                .requestMatchers("/new").hasRole(ROLE_PLATFORM_ADMIN)
                .requestMatchers("/v1/internal/platform-admin/bootstrap").permitAll();

    }

    private void configureSensitiveOperationEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/security/sensitive-operations/**").permitAll();

    }

    private void configureSetupAuthenticationEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/auth/set-up").hasRole(ROLE_PLATFORM_ADMIN);

    }

    private void configureCitiesEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/cities/**").hasRole(ROLE_PLATFORM_ADMIN);

    }

    private void configureCnhEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/cnh/**").hasRole(ROLE_ADMIN);
    }

    private void configureInstitutionEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/institution/**").hasRole(ROLE_ADMIN);
    }

    private void configureVehicleEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/v1/vehicle/**").hasRole(ROLE_ADMIN);
    }

    private void configureAnyRequireAuthEndpoints(AuthorizeHttpRequestsConfigurer<?>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.anyRequest().authenticated();
    }
}
