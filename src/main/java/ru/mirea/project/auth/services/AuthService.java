package ru.mirea.project.auth.services;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.mirea.project.account.models.UserAccount;
import ru.mirea.project.account.repositories.UserAccountRepository;
import ru.mirea.project.auth.dto.*;
import ru.mirea.project.audit.services.AuditService;
import ru.mirea.project.audit.enums.AuditAction;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshSessionService refreshSessionService;
    private final String dummyHash;
    private final LoginAttemptService loginAttemptService;
    private final AuditService auditService;

    public AuthService(
            UserAccountRepository repository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshSessionService refreshSessionService,
            LoginAttemptService loginAttemptService,
            AuditService auditService
    ) {
        this.auditService = auditService;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshSessionService = refreshSessionService;
        this.loginAttemptService = loginAttemptService;
        this.dummyHash = passwordEncoder.encode(
                UUID.randomUUID().toString()
        );
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {

        String email = request.email().trim()
                .toLowerCase(Locale.ROOT);

        loginAttemptService.checkBlocked(email);

        UserAccount account = repository.findByEmail(email)
                .orElse(null);

        if (request.password()
                .getBytes(StandardCharsets.UTF_8).length > 72) {

            auditService.logLoginFailure(
                    account == null ? null : account.getId()
            );
            loginAttemptService.registerFailure(email);

            throw new BadCredentialsException(
                    "Неверный email или пароль."
            );
        }

        String hash = account == null
                ? dummyHash
                : account.getPasswordHash();

        boolean correctPassword = passwordEncoder.matches(
                request.password(),
                hash
        );

        if (account == null ||
                !correctPassword ||
                !account.isActive()) {

            auditService.logLoginFailure(
                    account == null ? null : account.getId()
            );
            loginAttemptService.registerFailure(email);

            throw new BadCredentialsException(
                    "Неверный email или пароль."
            );
        }

        String refreshToken = null;

        if (!account.isMustChangePassword()) {
            refreshToken = refreshSessionService.createSession(
                    account.getId()
            );
        }

        LoginResponse response = new LoginResponse(
                jwtService.generateAccessToken(account),
                refreshToken,
                "Bearer",
                jwtService.getExpiresIn(),
                AccountResponse.from(account)
        );

        loginAttemptService.registerSuccess(email);

        auditService.logLoginSuccess(account.getId());

        return response;
    }

    public AccountResponse getCurrentAccount(UUID id) {

        return AccountResponse.from(getActiveAccount(id));
    }

    @Transactional
    public void changePassword(
            UUID id,
            ChangePasswordRequest request
    ) {

        UserAccount account = getActiveAccount(id);

        if (request.oldPassword()
                .getBytes(StandardCharsets.UTF_8).length > 72 ||
                !passwordEncoder.matches(
                        request.oldPassword(),
                        account.getPasswordHash()
                )) {
            throw new BadCredentialsException(
                    "Неверный текущий пароль."
            );
        }

        String password = request.newPassword();

        if (password.length() < 4 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new IllegalArgumentException(
                    "Некорректная длина нового пароля."
            );
        }

        if (passwordEncoder.matches(
                password,
                account.getPasswordHash()
        )) {
            throw new IllegalArgumentException(
                    "Новый пароль должен отличаться от старого."
            );
        }

        account.setPasswordHash(
                passwordEncoder.encode(password)
        );

        account.setMustChangePassword(false);

        repository.save(account);

        refreshSessionService.revokeAllSessions(account.getId());

        auditService.log(
                AuditAction.PASSWORD_CHANGE,
                "ACCOUNT",
                account.getId(),
                "Сотрудник изменил пароль."
        );
    }

    private UserAccount getActiveAccount(UUID id) {

        return repository.findById(id)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new BadCredentialsException(
                        "Учётная запись недоступна."
                ));
    }
}
