package com.team.edumarket.config;

import com.team.edumarket.security.BearerTokenAuthenticationFilter;
import com.team.edumarket.security.RateLimitingFilter;
import com.team.edumarket.security.WorkspaceAccessInterceptor;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig implements WebMvcConfigurer {

    private final BearerTokenAuthenticationFilter bearerTokenAuthenticationFilter;
    private final RateLimitingFilter rateLimitingFilter;
    private final WorkspaceAccessInterceptor workspaceAccessInterceptor;
    private final String allowedOriginsCsv;

    public SecurityConfig(
            BearerTokenAuthenticationFilter bearerTokenAuthenticationFilter,
            RateLimitingFilter rateLimitingFilter,
            WorkspaceAccessInterceptor workspaceAccessInterceptor,
            @Value("${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}") String allowedOriginsCsv
    ) {
        this.bearerTokenAuthenticationFilter = bearerTokenAuthenticationFilter;
        this.rateLimitingFilter = rateLimitingFilter;
        this.workspaceAccessInterceptor = workspaceAccessInterceptor;
        this.allowedOriginsCsv = allowedOriginsCsv;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins.isEmpty()
                ? List.of("http://localhost:5173", "http://127.0.0.1:5173")
                : origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
        config.setExposedHeaders(List.of("Content-Disposition", "Retry-After"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"error\":\"Authentication required\"}");
                        })
                        .accessDeniedHandler((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"error\":\"Forbidden: insufficient role or permissions\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Explicitly block vulnerable legacy student-portal authentication endpoints
                        .requestMatchers("/api/student-portal/login", "/api/student-portal/register").denyAll()

                        // Block direct client calls to internal payment gateway authorization/intent endpoints
                        .requestMatchers("/api/v1/payment-gateway/intents", "/api/v1/payment-gateway/authorize").denyAll()

                        // Instructor-only course authoring & lifecycle endpoints (must precede public GET /api/courses/**)
                        .requestMatchers(HttpMethod.GET, "/api/courses/mine").hasRole("INSTRUCTOR")
                        .requestMatchers(HttpMethod.POST, "/api/courses", "/api/courses/**").hasRole("INSTRUCTOR")
                        .requestMatchers(HttpMethod.PUT, "/api/courses/**").hasRole("INSTRUCTOR")

                        // Public endpoints
                        .requestMatchers("/chatbot.html", "/api/chatbot/**", "/css/**", "/js/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/admin/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/payment-gateway/health").permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/courses",
                                "/api/courses/*",
                                "/api/public/instructors/**",
                                "/api/public/landing-pages/**",
                                "/api/student-portal/courses"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/affiliates/track-click").permitAll()

                        // Admin Portal APIs (strictly ADMIN only)
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")

                        // Authenticated common endpoints
                        .requestMatchers("/api/auth/me", "/api/auth/logout", "/api/workspaces/summary").authenticated()

                        // Role-locked workspaces
                        .requestMatchers("/api/workspaces/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/workspaces/instructor/**").hasRole("INSTRUCTOR")
                        .requestMatchers("/api/workspaces/student/**").hasRole("STUDENT")
                        .requestMatchers("/api/workspaces/affiliate/**").hasRole("AFFILIATE")

                        // Course, instructor & landing page management writes
                        .requestMatchers(
                                "/api/courses/**",
                                "/api/public/instructors/**",
                                "/api/landing-pages/**"
                        ).hasAnyRole("ADMIN", "INSTRUCTOR")

                        // Growth, campaigns, auto-poster, reports, leads, benchmarks
                        .requestMatchers(
                                "/api/v1/analytics/campaigns/**",
                                "/api/v1/analytics/**",
                                "/api/v1/social-posts/**",
                                "/api/v1/reports/**",
                                "/api/leads/kanban/**",
                                "/api/leads/**",
                                "/api/benchmarks/**"
                        ).hasAnyRole("ADMIN", "INSTRUCTOR")

                        // Affiliate portal: attribution restricted to ADMIN to prevent cross-enrollment fraud
                        .requestMatchers(HttpMethod.PATCH, "/api/affiliates/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/affiliates/attribute").hasRole("ADMIN")
                        .requestMatchers("/api/affiliates/**").hasAnyRole("AFFILIATE", "ADMIN")

                        // Notifications: personal inbox for authenticated users (ownership checked); admin broadcast/segments for ADMIN only
                        .requestMatchers("/api/v1/notifications/inbox/**").authenticated()
                        .requestMatchers("/api/v1/notifications/**").hasRole("ADMIN")

                        // Student-only commerce, wishlist, recommendations, referrals, rewards
                        // Admin is explicitly blocked from purchasing/enrolling; Admin has read-only access to students/payments/invoices for monitoring.
                        // SSLCommerz IPN is server-to-server and strictly validated against SSLCommerz Order Validation API.
                        .requestMatchers(HttpMethod.POST, "/api/v1/checkout/sslcommerz/ipn").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/checkout/students").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/checkout/payments").hasAnyRole("STUDENT", "ADMIN")
                        .requestMatchers("/api/v1/checkout/**").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/invoices/**").hasAnyRole("STUDENT", "ADMIN")
                        .requestMatchers("/api/v1/invoices/**").denyAll()
                        .requestMatchers("/api/wishlist/**").hasRole("STUDENT")
                        .requestMatchers("/api/cart/**").hasRole("STUDENT")
                        .requestMatchers("/api/recommendations/**").hasRole("STUDENT")
                        .requestMatchers("/api/referrals/**").hasRole("STUDENT")
                        .requestMatchers("/api/rewards/**").hasRole("STUDENT")

                        // Direct messages (actor derived from verified JWT in controller)
                        .requestMatchers("/api/messages/**").authenticated()

                        .anyRequest().authenticated()
                )
                .addFilterBefore(bearerTokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitingFilter, BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(workspaceAccessInterceptor).addPathPatterns("/api/workspaces/**");
    }
}
