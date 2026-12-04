package com.legatum.auth;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.legatum.demo.DemoSessionService;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final DemoSessionService demoSessions;

    AuthController(DemoSessionService demoSessions) {
        this.demoSessions = demoSessions;
    }

    private static final UUID DEMO_SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String DEMO_PASSWORD = "legatum-demo";

    @GetMapping("/csrf")
    CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getParameterName(), token.getToken());
    }

    @GetMapping("/demo-accounts")
    DemoAccessResponse demoAccounts() {
        return new DemoAccessResponse(
                DEMO_SESSION_ID,
                DEMO_PASSWORD,
                List.of(
                        new DemoAccount("titular@legatum.demo", "Titular", UserRole.INVESTOR),
                        new DemoAccount("beneficiario@legatum.demo", "Beneficiário", UserRole.BENEFICIARY),
                        new DemoAccount("confirmador@legatum.demo", "Confirmador", UserRole.CONFIRMER),
                        new DemoAccount("analista@legatum.demo", "Analista", UserRole.ANALYST),
                        new DemoAccount("executor@legatum.demo", "Executor", UserRole.OPERATOR)));
    }

    @PostMapping("/demo-session")
    DemoSessionService.DemoSession createDemoSession(
            @org.springframework.web.bind.annotation.CookieValue(name="LEGATUM_VISITOR",required=false) String visitor,
            @org.springframework.web.bind.annotation.RequestHeader(name="X-Demo-Session",required=false) UUID previous,
            @org.springframework.beans.factory.annotation.Value("${server.servlet.session.cookie.secure:false}") boolean secure,
            jakarta.servlet.http.HttpServletResponse response) {
        UUID id=previous;
        if(visitor!=null) {
            try { id=UUID.fromString(visitor); } catch(IllegalArgumentException ignored) { id=null; }
        }
        var access=demoSessions.open(id);
        response.addHeader("Set-Cookie",org.springframework.http.ResponseCookie.from("LEGATUM_VISITOR",access.sessionId().toString())
                .path("/api/auth/demo-session").sameSite("Strict").httpOnly(true).secure(secure).maxAge(86400).build().toString());
        return access;
    }

    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return new CurrentUserResponse(user.userId(), user.sessionId(), user.fullName(), user.email(), user.role());
    }

    record CsrfResponse(String headerName, String parameterName, String token) {
    }

    record DemoAccessResponse(UUID sessionId, String password, List<DemoAccount> accounts) {
    }

    record DemoAccount(String email, String label, UserRole role) {
    }

    record CurrentUserResponse(UUID userId, UUID sessionId, String fullName, String email, UserRole role) {
    }
}
