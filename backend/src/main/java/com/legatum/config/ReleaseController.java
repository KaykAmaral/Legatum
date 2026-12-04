package com.legatum.config;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReleaseController {
    private final JdbcTemplate jdbc;
    private final String revision;
    ReleaseController(JdbcTemplate jdbc,@Value("${RENDER_GIT_COMMIT:local}") String revision) {
        this.jdbc=jdbc;
        this.revision=revision;
    }

    @GetMapping("/api/release")
    Map<String,String> release() {
        jdbc.queryForObject("SELECT 1",Integer.class);
        return Map.of("revision",revision);
    }
}
