package com.legatum.demo;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class DemoJurisdictionCatalog {
    private final JdbcTemplate jdbc;
    DemoJurisdictionCatalog(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    record Country(String code,String name,String currency,String ruleCode,int ruleVersion) {}

    List<Country> available() {
        return jdbc.query("""
                SELECT m.country_code,m.country_name,m.currency,m.rule_code,r.version
                FROM demo_country_jurisdictions m
                JOIN LATERAL (SELECT version FROM jurisdiction_rules
                    WHERE code=m.rule_code AND effective_from<=NOW()
                    ORDER BY effective_from DESC,version DESC LIMIT 1) r ON TRUE
                WHERE m.active ORDER BY m.country_name
                """,(rs,n)->new Country(rs.getString(1).trim(),rs.getString(2),rs.getString(3).trim(),
                    rs.getString(4).trim(),rs.getInt(5)));
    }

    Country require(String code) {
        return available().stream().filter(c->c.code().equals(code)).findFirst()
                .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "País sem regra fictícia vigente configurada"));
    }
}
