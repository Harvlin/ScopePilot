package com.scopepilot.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.Set;

@Configuration
@Profile("prod")
public class DdlAutoGuard {

    private static final Set<String> ALLOWED_PROD_DDL_AUTO = Set.of("validate", "none");

    public DdlAutoGuard(@Value("${spring.jpa.hibernate.ddl-auto}") String ddlAuto) {
        // Flyway owns the schema in prod; Hibernate must never alter it.
        if (!ALLOWED_PROD_DDL_AUTO.contains(ddlAuto)) {
            throw new IllegalStateException(
                    "ddl-auto='" + ddlAuto + "' is not allowed in prod; use 'validate' or 'none'");
        }
    }
}
