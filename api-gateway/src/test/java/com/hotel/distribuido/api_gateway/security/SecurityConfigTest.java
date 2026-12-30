package com.hotel.distribuido.api_gateway.security;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
@Import({SecurityConfig.class, CorrelationIdFilter.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsProtectedRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/api/reservas"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMalformedToken() throws Exception {
        mockMvc.perform(get("/api/reservas")
                .header("Authorization", "Bearer token-invalido"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsLoginWithoutToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(result -> {
                int status = result.getResponse().getStatus();
                if (status == 401 || status == 403) {
                    throw new AssertionError("El login publico fue bloqueado con " + status);
                }
            });
    }

    @Test
    void clientCannotModifyRooms() throws Exception {
        mockMvc.perform(post("/api/habitaciones")
                .with(jwtWithRole("CLIENTE")))
            .andExpect(status().isForbidden());
    }

    @Test
    void administratorCanReachRoomWriteAuthorization() throws Exception {
        mockMvc.perform(post("/api/habitaciones")
                .with(jwtWithRole("ADMINISTRADOR")))
            .andExpect(result -> {
                int status = result.getResponse().getStatus();
                if (status == 401 || status == 403) {
                    throw new AssertionError("El administrador fue rechazado con " + status);
                }
            });
    }

    @Test
    void receptionistCanReachReservationAuthorization() throws Exception {
        mockMvc.perform(post("/api/reservas")
                .with(jwtWithRole("RECEPCIONISTA")))
            .andExpect(result -> {
                int status = result.getResponse().getStatus();
                if (status == 401 || status == 403) {
                    throw new AssertionError("El recepcionista fue rechazado con " + status);
                }
            });
    }

    @Test
    void unknownRoleCannotCreateReservation() throws Exception {
        mockMvc.perform(post("/api/reservas")
                .with(jwtWithRole("GERENTE")))
            .andExpect(status().isForbidden());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor jwtWithRole(String role) {
        return jwt().jwt(token -> token
            .issuer("hotel-distribuido")
            .audience(List.of("hotel-api"))
            .subject("usuario-de-prueba")
            .claim("roles", List.of(role)))
            .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
