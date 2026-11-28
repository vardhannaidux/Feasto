package com.klef.sdp.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.klef.sdp.entity.Role;
import com.klef.sdp.entity.User;
import com.klef.sdp.repository.UserRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(
    name = "feasto.demo.seed.enabled",
    havingValue = "true",
    matchIfMissing = false
)
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${feasto.demo.admin.email:admin@feasto.com}")
    private String adminEmail;

    @Value("${feasto.demo.admin.password:FeastoAdmin@2026}")
    private String adminPassword;

    @Value("${feasto.demo.manager.email:manager.hyd@feasto.com}")
    private String managerEmail;

    @Value("${feasto.demo.manager.password:FeastoManager@2026}")
    private String managerPassword;

    @Value("${feasto.demo.customer.email:customer@feasto.com}")
    private String customerEmail;

    @Value("${feasto.demo.customer.password:FeastoCustomer@2026}")
    private String customerPassword;

    public DataInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedIfMissing(
                adminEmail,
                adminPassword,
                "Super Admin",
                "9000000001",
                Role.SUPER_ADMIN,
                "GLOBAL",
                "Feasto HQ, Hyderabad"
        );
        seedIfMissing(
                managerEmail,
                managerPassword,
                "Hyderabad Regional Manager",
                "9000000002",
                Role.REGIONAL_MANAGER,
                "HYDERABAD",
                "Banjara Hills, Hyderabad"
        );
        seedIfMissing(
                customerEmail,
                customerPassword,
                "Demo Customer",
                "9000000003",
                Role.CUSTOMER,
                "HYDERABAD",
                "Jubilee Hills, Hyderabad"
        );
    }

    private void seedIfMissing(
            String email,
            String rawPassword,
            String name,
            String phone,
            Role role,
            String region,
            String address) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(rawPassword)) {
            return;
        }
        if (userRepository.findByEmail(email).isPresent()) {
            log.info("Demo account already exists for {} (skipping)", email);
            return;
        }
        if (userRepository.existsByPhone(phone)) {
            log.info("Demo phone already in use for {} (skipping)", email);
            return;
        }

        User user = User.builder()
                .name(name)
                .email(email)
                .password(passwordEncoder.encode(rawPassword))
                .phone(phone)
                .role(role)
                .region(region)
                .address(address)
                .build();

        userRepository.save(user);
        log.info("Seeded demo {} account: {}", role, email);
    }
}
