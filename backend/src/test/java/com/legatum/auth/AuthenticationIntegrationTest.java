package com.legatum.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationIntegrationTest {

    private static final String USERNAME =
            "00000000-0000-0000-0000-000000000001|confirmador@legatum.demo";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Transactional
    void createsIndependentDemoSessionsWithTwoCompleteFamilyPortfolios() throws Exception {
        var first = mvc.perform(post("/api/auth/demo-session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accounts.length()").value(5))
                .andExpect(jsonPath("$.accounts[0].role").value("INVESTOR"))
                .andReturn();
        var second = mvc.perform(post("/api/auth/demo-session"))
                .andExpect(status().isOk())
                .andReturn();

        var firstSession = UUID.fromString(JsonPath.read(
                first.getResponse().getContentAsString(), "$.sessionId"));
        var secondSession = UUID.fromString(JsonPath.read(
                second.getResponse().getContentAsString(), "$.sessionId"));

        assertThat(firstSession).isNotEqualTo(secondSession);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM portfolios WHERE session_id = ?",
                Integer.class, firstSession)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM portfolios WHERE session_id = ?",
                Integer.class, secondSession)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE session_id = ? AND active = TRUE",
                Integer.class, firstSession)).isEqualTo(6);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM succession_plans WHERE session_id = ?",
                Integer.class, firstSession)).isEqualTo(2);
    }

    @Test
    void authenticatesPublicDemoAccountAndKeepsItsRoleAndSession() throws Exception {
        var login = mvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", USERNAME)
                        .param("password", "legatum-demo"))
                .andExpect(status().isNoContent())
                .andReturn();

        var session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("confirmador@legatum.demo"))
                .andExpect(jsonPath("$.role").value("CONFIRMER"))
                .andExpect(jsonPath("$.sessionId")
                        .value("00000000-0000-0000-0000-000000000001"));
    }

    @Test
    void authenticatesTheSecondPublicConfirmerAccount() throws Exception {
        var login = mvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username",
                                "00000000-0000-0000-0000-000000000001|confirmador2@legatum.demo")
                        .param("password", "legatum-demo"))
                .andExpect(status().isNoContent())
                .andReturn();

        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("confirmador2@legatum.demo"))
                .andExpect(jsonPath("$.role").value("CONFIRMER"));
    }

    @Test
    void rejectsAnInvalidPassword() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", USERNAME)
                        .param("password", "senha-incorreta"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsProtectedAccessWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }
}
