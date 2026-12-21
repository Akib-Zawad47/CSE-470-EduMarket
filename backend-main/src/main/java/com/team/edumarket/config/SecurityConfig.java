package com.team.edumarket.config;

import com.team.edumarket.security.BearerTokenAuthenticationFilter;
import com.team.edumarket.security.WorkspaceAccessInterceptor;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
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
    private final WorkspaceAccessInterceptor workspaceAccessInterceptor;

    public SecurityConfig(
            BearerTokenAuthenticationFilter bearerTokenAuthenticationFilter,
            WorkspaceAccessInterceptor workspaceAccessInterceptor
    ) {
        this.bearerTokenAuthenticationFilter = bearerTokenAuthenticationFilter;
        this.workspaceAccessInterceptor = workspaceAccessInterceptor;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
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
                            res.getWriter().write("{\"error\":\"Forbidden: insufficient role\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/chatbot.html", "/api/chatbot/**", "/css/**", "/js/**").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/payment-gateway/health").permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/courses/**",
                                "/api/public/instructors/**",
                                "/api/public/landing-pages/**",
                                "/api/student-portal/courses"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/affiliates/track-click").permitAll()

                        .requestMatchers("/api/auth/me", "/api/workspaces/summary").authenticated()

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

                        // Affiliate portal 
                        .requestMatchers(HttpMethod.PATCH, "/api/affiliates/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/affiliates/attribute").authenticated()
                        .requestMatchers("/api/affiliates/**").hasAnyRole("AFFILIATE", "ADMIN")

                        // Notifications: personal inbox for any signed-in user; broadcasts/segments for ADMIN only
                        .requestMatchers("/api/v1/notifications/inbox/**").authenticated()
                        .requestMatchers("/api/v1/notifications/**").hasRole("ADMIN")

                        // Student wishlist & commerce
                        .requestMatchers("/api/wishlist/**").hasAnyRole("STUDENT", "ADMIN")
                        .requestMatchers(
                                "/api/v1/checkout/**",
                                "/api/v1/invoices/**",
                                "/api/v1/payment-gateway/**",
                                "/api/cart/**",
                                "/api/recommendations/**",
                                "/api/referrals/**",
                                "/api/rewards/**"
                        ).hasAnyRole("STUDENT", "ADMIN")

                        // Direct messages
                        .requestMatchers("/api/messages/**").authenticated()

                        // Legacy /api/student-portal/login & register stay blocked intentionally
                        .anyRequest().authenticated()
                )
                .addFilterBefore(bearerTokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(workspaceAccessInterceptor).addPathPatterns("/api/workspaces/**");
    }
}