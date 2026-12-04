package com.legatum.config;

import com.legatum.auth.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class SessionExpiryConfig implements WebMvcConfigurer, HandlerInterceptor {
    private final JdbcTemplate jdbc;
    SessionExpiryConfig(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns(
                "/api/auth/csrf","/api/auth/login","/api/auth/demo-session","/api/auth/demo-accounts");
    }

    public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) throws Exception {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null || !(authentication.getPrincipal() instanceof AuthenticatedUser actor)) return true;
        boolean active=Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM demo_sessions s JOIN users u ON u.session_id=s.id
                    WHERE s.id=? AND s.expires_at>NOW() AND u.id=? AND u.active)
                """,Boolean.class,actor.sessionId(),actor.userId()));
        if(active) {
            if(request.getRequestURI().startsWith("/api/demo/families/") && actor.role()!=com.legatum.auth.UserRole.OPERATOR) {
                var route=request.getAttribute(org.springframework.web.servlet.HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
                var session=request.getSession(false);
                var selected=session==null?null:session.getAttribute("demoFamily");
                if(!(route instanceof java.util.Map<?,?> variables) || selected==null || !selected.equals(variables.get("familyId"))) {
                    response.sendError(403,"Selecione o perfil na família deste processo");
                    return false;
                }
            }
            return true;
        }
        var session=request.getSession(false);
        if(session!=null) session.invalidate();
        SecurityContextHolder.clearContext();
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"detail\":\"Sessão expirada. Acesse novamente a demonstração.\"}");
        return false;
    }
}
