package com.sakshi.flashsale.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.sakshi.flashsale.security.JwtAuthFilter;
import com.sakshi.flashsale.security.JwtProperties;
import com.sakshi.flashsale.security.JwtTokenProvider;
import com.sakshi.flashsale.security.SessionProperties;
import com.sakshi.flashsale.user.UserRepository;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({JwtProperties.class, SessionProperties.class})
public class WebSecurityConfig {

    private static final String[] PUBLIC_DOCS = {"/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**"};

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public WebSecurityConfig(JwtTokenProvider jwtTokenProvider, UserRepository userRepository,
                             @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)            // token in a header; refresh cookie is SameSite=Strict
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)       // Basic is gone; JWT only
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // first matching rule wins, so specific rules go first
                        .requestMatchers(PUBLIC_DOCS).permitAll()
                        // prometheus: no login, protected by network (internal management port in prod)
                        .requestMatchers("/actuator/health/**", "/actuator/prometheus", "/error").permitAll()
                        // logout-all is not here on purpose: it needs a valid access token
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/signup", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products/**", "/api/v1/flash-sales/**", "/api/v1/demo/**").permitAll()
                        // everything else needs a login; which permission is decided by @PreAuthorize on the method
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        // no or bad login -> 401, logged in but not allowed -> 403, both in our JSON shape
                        .authenticationEntryPoint((request, response, exception) ->
                                handlerExceptionResolver.resolveException(request, response, null, exception))
                        .accessDeniedHandler((request, response, exception) ->
                                handlerExceptionResolver.resolveException(request, response, null, exception)))
                .addFilterBefore(new JwtAuthFilter(jwtTokenProvider, userRepository, handlerExceptionResolver),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    // Exposes the manager Boot builds from UserService + PasswordEncoder, for the login endpoint
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}