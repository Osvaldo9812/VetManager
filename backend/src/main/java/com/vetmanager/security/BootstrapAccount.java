package com.vetmanager.security;

import com.vetmanager.users.RbacService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
@Profile("mysql & (auth-bootstrap | rbac-bootstrap)")
class BootstrapAccount {

    @Bean
    ApplicationRunner createInitialAccount(RbacService rbac, Environment environment,
            @Value("${VET_BOOTSTRAP_LOGIN}") String login,
            @Value("${VET_BOOTSTRAP_PASSWORD:}") String password) {
        return args -> {
            boolean create = environment.acceptsProfiles(Profiles.of("auth-bootstrap"));
            if (login.isBlank() || login.strip().length() > 80) {
                throw new IllegalArgumentException("Usuario de aprovisionamiento inválido.");
            }
            rbac.bootstrap(login, password, create);
        };
    }
}
