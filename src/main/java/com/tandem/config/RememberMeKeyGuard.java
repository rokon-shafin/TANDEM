package com.tandem.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class RememberMeKeyGuard implements ApplicationRunner {
    static final String DEVELOPMENT_KEY = "tandem-local-development-key-change-before-deployment";
    private final Environment environment;

    public RememberMeKeyGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        String key = environment.getProperty("tandem.security.remember-me-key", "");
        String[] profiles = environment.getActiveProfiles();
        boolean devProfile = profiles.length == 1 && "dev".equals(profiles[0]);
        if (key.isBlank() || (DEVELOPMENT_KEY.equals(key) && !devProfile)) {
            throw new IllegalStateException("Set a unique TANDEM_REMEMBER_ME_KEY outside the explicit dev profile.");
        }
    }
}
