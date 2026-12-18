package com.foodnova.config;

import com.foodnova.security.JwtFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtFilter jwtFilter) throws Exception {
        http.csrf(c -> c.disable())
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"error\":\"LOGIN_NEEDED\",\"message\":\"Please log in\"}");
                })
                .accessDeniedHandler((req, res, ex) -> {
                    res.setStatus(403);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"error\":\"FORBIDDEN\",\"message\":\"Not allowed\"}");
                }))
            .authorizeHttpRequests(a -> a
                // Static PWA, public reads, guest entry, live updates
                .requestMatchers("/api/auth/login", "/api/auth/signup", "/api/guest/session").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/canteens/**", "/api/track/**", "/api/keys/**").permitAll()
                .requestMatchers("/ws/**", "/actuator/health").permitAll()
                .requestMatchers("/api/orders/**").hasAnyRole("STUDENT", "GUEST")
                .requestMatchers("/api/counter/**").hasAnyRole("COUNTER", "ADMIN")
                .requestMatchers("/api/kitchen/**").hasAnyRole("KITCHEN", "ADMIN")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
