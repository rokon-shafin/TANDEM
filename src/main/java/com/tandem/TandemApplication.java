package com.tandem;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;

@SpringBootApplication @org.springframework.scheduling.annotation.EnableScheduling @org.springframework.scheduling.annotation.EnableAsync
public class TandemApplication {
    public static void main(String[] args) { SpringApplication.run(TandemApplication.class, args); }

    @org.springframework.context.annotation.Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
    Clock applicationClock() { return Clock.systemUTC(); }

    @org.springframework.context.annotation.Bean
    CommandLineRunner initializeMasterAdmin(UserAccountRepository users, PasswordEncoder encoder,
            org.springframework.core.env.Environment environment) {
        return args -> {
            String email = environment.getProperty("app.admin.email", "");
            String password = environment.getProperty("app.admin.password", "");
            if (email.isBlank() && password.isBlank()) return;
            if (email.isBlank() || !com.tandem.security.PasswordPolicy.isValid(password))
                throw new IllegalStateException("Set TANDEM_ADMIN_EMAIL and a TANDEM_ADMIN_PASSWORD of 12 to 72 UTF-8 bytes together.");
            if (!users.existsByEmailIgnoreCase(email)) {
                UserAccount admin = new UserAccount();
                admin.setEmail(email.trim().toLowerCase());
                admin.setDisplayName("Master Admin");
                admin.setPasswordHash(encoder.encode(password));
                admin.setRole(UserAccount.Role.MASTER_ADMIN);
                admin.setTimezone(java.util.Objects.requireNonNullElse(environment.getProperty("app.time-zone"), "Asia/Dhaka"));
                users.save(admin);
            }
        };
    }
}
