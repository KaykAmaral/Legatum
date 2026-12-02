package com.legatum.auth;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationIntegrationTest {

    private static final String USERNAME =
            "00000000-0000-0000-0000-000000000001|confirmador@legatum.demo";

    @Autowired
    private MockMvc mvc;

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
