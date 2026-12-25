package com.sakshi.flashsale.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.security.RefreshTokens;

import jakarta.servlet.http.Cookie;

// Login, refresh, rotation, logout and the session limit against real Postgres
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "secret123";
    private static final String COOKIE = "refresh_token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void login_setsHttpOnlyRefreshCookie_andStoresOnlyItsHash() throws Exception {
        String email = signup();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andExpect(cookie().httpOnly(COOKIE, true))
                .andExpect(cookie().path(COOKIE, "/api/v1/auth"))
                .andReturn();
        String rawToken = result.getResponse().getCookie(COOKIE).getValue();

        List<SessionEntity> sessions = sessionsOf(email);
        assertThat(sessions).hasSize(1);
        assertThat(sessions.getFirst().getRefreshTokenHash())
                .isEqualTo(RefreshTokens.hash(rawToken))
                .isNotEqualTo(rawToken);
    }

    @Test
    void refresh_givesNewTokens_andTheOldRefreshTokenStopsWorking() throws Exception {
        String first = refreshCookieFrom(login(signup()));

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andReturn();
        String second = refreshCookieFrom(refreshed);
        assertThat(second).isNotEqualTo(first);

        // Reusing the rotated token fails: a stolen copy works at most once
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, first)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid or expired refresh token"));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, second)))
                .andExpect(status().isOk());
    }

    @Test
    void refresh_withoutCookie_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_deletesTheSession_andClearsTheCookie() throws Exception {
        String token = refreshCookieFrom(login(signup()));

        mockMvc.perform(post("/api/v1/auth/logout").cookie(new Cookie(COOKIE, token)))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge(COOKIE, 0));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void thirdLogin_dropsTheOldestSession() throws Exception {
        String email = signup();
        String firstDevice = refreshCookieFrom(login(email));
        login(email);
        String thirdDevice = refreshCookieFrom(login(email));

        assertThat(sessionsOf(email)).hasSize(2);                               // limit is 2

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, firstDevice)))
                .andExpect(status().isUnauthorized());                          // oldest device logged out
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, thirdDevice)))
                .andExpect(status().isOk());
    }

    @Test
    void logoutEverywhere_endsAllSessions() throws Exception {
        String email = signup();
        MvcResult phone = login(email);
        String laptopToken = refreshCookieFrom(login(email));
        String accessToken = JsonPath.read(phone.getResponse().getContentAsString(), "$.data.accessToken");

        mockMvc.perform(post("/api/v1/auth/logout-all").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        assertThat(sessionsOf(email)).isEmpty();
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, laptopToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEverywhere_withoutAccessToken_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout-all"))
                .andExpect(status().isUnauthorized());
    }

    private String signup() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"Tester\"}"))
                .andExpect(status().isCreated());
        return email;
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private String refreshCookieFrom(MvcResult result) {
        return result.getResponse().getCookie(COOKIE).getValue();
    }

    private String credentials(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
    }

    private List<SessionEntity> sessionsOf(String email) {
        Long userId = userRepository.findByEmail(email).orElseThrow().getId();
        return sessionRepository.findByUserIdOrderByLastUsedAtAsc(userId);
    }
}