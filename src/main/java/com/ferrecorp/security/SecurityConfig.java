package com.ferrecorp.security;

import com.ferrecorp.repository.EmpleadoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;

/**
 * Control de acceso por rol (RF02, RNF05).
 * Sin token o con token vencido → 401; con un rol sin permiso → 403.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(); // RNF03
    }

    @Bean
    public SecurityFilterChain cadenaSeguridad(HttpSecurity http, JwtService jwtService,
                                               EmpleadoRepository empleados, SesionesActivas sesiones,
                                               @Value("${ferrecorp.limite.por-empleado:300}") int limitePorEmpleado,
                                               @Value("${ferrecorp.limite.por-ip:600}") int limitePorIp) throws Exception {
        http
                // La API no usa cookies de sesión: el token viaja en la cabecera, así que no aplica CSRF.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // C29: cabeceras contra inyección de código, incrustar la página en otros sitios y fugas de datos.
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; "
                                        + "connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; "
                                        + "frame-ancestors 'none'"))
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()"))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000)))
                .authorizeHttpRequests(rutas -> rutas
                        // Pantallas y recursos estáticos: la protección real está en la API.
                        .requestMatchers(HttpMethod.GET, "/", "/*.html", "/css/**", "/js/**", "/img/**", "/favicon.ico").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/logout").permitAll()
                        .requestMatchers("/error").permitAll()
                        // RNF05: empleados, sedes e inventario (incluido el ingreso de mercadería) son solo del Encargado.
                        .requestMatchers("/api/empleados/**", "/api/sedes/**", "/api/productos/**",
                                "/api/proveedores/**", "/api/inventario/**").hasRole("ENCARGADO")
                        // PS3-2: el Encargado lista clientes; el Vendedor los busca y registra durante el ticket.
                        .requestMatchers("/api/clientes/**").hasAnyRole("ENCARGADO", "VENDEDOR")
                        // RNF05: el ticket de pedido es solo del Vendedor.
                        .requestMatchers("/api/tickets/**").hasRole("VENDEDOR")
                        // RNF05: cajas y consulta de ventas son del Encargado; apertura, cobro y cierre, del Cajero.
                        .requestMatchers("/api/cajas/**", "/api/ventas/**", "/api/comprobantes/**", "/api/finanzas/**",
                                "/api/padron/**", "/api/dashboard/**").hasRole("ENCARGADO")
                        .requestMatchers("/api/mi-caja/**", "/api/cobro/**").hasRole("CAJERO")
                        // C16: el Cajero ve el QR de Yape al cobrar; solo el Encargado lo cambia.
                        .requestMatchers(HttpMethod.GET, "/api/yape/qr").hasAnyRole("CAJERO", "ENCARGADO")
                        .requestMatchers("/api/yape/**").hasRole("ENCARGADO")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                escribirError(res, HttpServletResponse.SC_UNAUTHORIZED,
                                        "Su sesión expiró o no ha iniciado sesión"))
                        .accessDeniedHandler((req, res, ex) ->
                                escribirError(res, HttpServletResponse.SC_FORBIDDEN,
                                        "No tiene permiso para usar esta opción")))
                .addFilterBefore(new JwtFiltro(jwtService, empleados, sesiones), UsernamePasswordAuthenticationFilter.class)
                // C38: va después del JWT para contar también por empleado (además de por IP).
                .addFilterAfter(new LimitePeticiones(limitePorEmpleado, limitePorIp, Clock.systemUTC()), JwtFiltro.class);
        return http.build();
    }

    private static void escribirError(HttpServletResponse res, int estado, String mensaje) throws IOException {
        res.setStatus(estado);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write("{\"mensaje\":\"" + mensaje + "\"}");
    }
}
