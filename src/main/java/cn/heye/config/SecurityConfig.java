package cn.heye.config;

import cn.heye.repository.AccountRepository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    BCryptPasswordEncoder encoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(AccountRepository accounts) {
        return login -> {
            var a =
                    accounts.findByUsername(login)
                            .orElseThrow(() -> new UsernameNotFoundException(login));
            return User.withUsername(a.getUsername())
                    .password(a.getPasswordHash())
                    .roles(a.getRole())
                    .disabled(!a.isEnabled())
                    .build();
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers("/admin/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers("/farmer/**")
                                        .hasRole("FARMER")
                                        .requestMatchers("/notifications", "/notifications/**")
                                        .hasRole("FARMER")
                                        .requestMatchers("/reviews", "/reviews/**")
                                        .authenticated()
                                        .requestMatchers("/manage", "/manage/**")
                                        .hasAnyRole("ADMIN", "FARMER")
                                        .requestMatchers(
                                                "/orders",
                                                "/orders/**",
                                                "/checkout",
                                                "/favorites",
                                                "/favorites/**")
                                        .authenticated()
                                        .anyRequest()
                                        .permitAll())
                .formLogin(
                        login ->
                                login.loginPage("/login")
                                        .defaultSuccessUrl("/welcome")
                                        .failureUrl("/login?failed")
                                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
                .build();
    }
}
