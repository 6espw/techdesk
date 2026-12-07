package com.techdesk.user;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.techdesk.common.TextNormalizer;

/**
 * Creates extra local accounts (for example real test users who agreed to receive notification
 * e-mails) from the git-ignored {@code .env} file, so no personal data is stored in the repository.
 *
 * <p>Format of {@code TECHDESK_LOCAL_ACCOUNTS}: {@code ROLE|Full name|e-mail}, entries separated by
 * {@code ;}. All of them get {@code TECHDESK_LOCAL_ACCOUNTS_PASSWORD} as initial password. Existing
 * accounts are left unchanged. Accounts are created through {@link UserService}, the same logic as
 * the user management page.
 */
@Component
public class LocalAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalAccountInitializer.class);

    private final UserService userService;
    private final UserRepository userRepository;
    private final String entries;
    private final String password;

    public LocalAccountInitializer(UserService userService, UserRepository userRepository,
                                   @Value("${techdesk.local-accounts.entries:}") String entries,
                                   @Value("${techdesk.local-accounts.password:}") String password) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.entries = entries;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(entries)) {
            return;
        }
        if (password == null || password.length() < 8) {
            log.warn("TECHDESK_LOCAL_ACCOUNTS is set, but TECHDESK_LOCAL_ACCOUNTS_PASSWORD has fewer than 8 characters; "
                    + "no local accounts were created");
            return;
        }
        for (String entry : entries.split(";")) {
            if (StringUtils.hasText(entry)) {
                createIfMissing(entry.trim());
            }
        }
    }

    private void createIfMissing(String entry) {
        String[] parts = entry.split("\\|");
        if (parts.length != 3) {
            log.warn("Ignoring a local account entry; expected ROLE|Full name|e-mail");
            return;
        }
        try {
            Role role = Role.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
            String email = TextNormalizer.normalizeEmail(parts[2]);
            if (userRepository.existsByEmail(email)) {
                return;
            }
            userService.createUser(new CreateUserRequest(email, parts[1].trim(), role, null, password));
            log.info("Created local {} account (id hidden in logs)", role);
        } catch (RuntimeException e) {
            log.warn("Could not create a local account: {}", e.getMessage());
        }
    }
}
