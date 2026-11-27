package com.sentineltrade;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import com.sentineltrade.Model.Session;
import com.sentineltrade.Model.UserRole;

public final class AuthService {
    private static final int SALT_LENGTH = 16;
    private static final int HASH_ITERATIONS = 120_000;
    private static final int HASH_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, Account> accounts = new HashMap<>();
    private final Clock clock;

    public AuthService(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    synchronized void createAccount(String username, String password, String mfaCode,
                                    UserRole role, String investorId) {
        String normalizedUsername = normalizeUsername(username);
        validateAccount(username, password, mfaCode, role, investorId);
        if (accounts.containsKey(normalizedUsername)) {
            throw new IllegalArgumentException("Usuário já cadastrado");
        }

        byte[] passwordSalt = randomSalt();
        byte[] mfaSalt = randomSalt();
        accounts.put(normalizedUsername, new Account(
                hashPassword(password, passwordSalt),
                passwordSalt,
                hashMfaCode(mfaCode, mfaSalt),
                mfaSalt,
                role,
                investorId
        ));
    }

    synchronized void validateNewAccount(String username, String password, String mfaCode,
                                         UserRole role, String investorId) {
        validateAccount(username, password, mfaCode, role, investorId);
        if (accounts.containsKey(normalizeUsername(username))) {
            throw new IllegalArgumentException("Usuário já cadastrado");
        }
    }

    public synchronized Session authenticate(String username, String password, String mfaCode) {
        String normalizedUsername;
        try {
            normalizedUsername = normalizeUsername(username);
        } catch (IllegalArgumentException exception) {
            throw invalidCredentials();
        }
        Account account = accounts.get(normalizedUsername);
        if (account == null || password == null || mfaCode == null) {
            throw invalidCredentials();
        }

        byte[] passwordHash = hashPassword(password, account.passwordSalt());
        byte[] mfaHash = hashMfaCode(mfaCode, account.mfaSalt());
        boolean validPassword = MessageDigest.isEqual(account.passwordHash(), passwordHash);
        boolean validMfa = MessageDigest.isEqual(account.mfaHash(), mfaHash);
        if (!validPassword || !validMfa) {
            throw invalidCredentials();
        }
        return new Session(normalizedUsername, account.role(), account.investorId(), clock.instant());
    }

    private static SecurityException invalidCredentials() {
        return new SecurityException("Usuário, senha ou segundo fator inválido");
    }

    private static String normalizeUsername(String username) {
        if (username == null) {
            throw new IllegalArgumentException("Usuário obrigatório");
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[a-z0-9._-]{3,32}$")) {
            throw new IllegalArgumentException("Usuário inválido");
        }
        return normalized;
    }

    private static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw new IllegalArgumentException("A senha deve ter entre 8 e 128 caracteres");
        }
    }

    private static void validateAccount(String username, String password, String mfaCode,
                                        UserRole role, String investorId) {
        normalizeUsername(username);
        validatePassword(password);
        validateMfaCode(mfaCode);
        Objects.requireNonNull(role);
        if (role == UserRole.INVESTOR && (investorId == null || investorId.isBlank())) {
            throw new IllegalArgumentException("Conta de investidor precisa estar vinculada a um investidor");
        }
        if (role != UserRole.INVESTOR && investorId != null) {
            throw new IllegalArgumentException("Somente contas de investidor podem ter carteira vinculada");
        }
    }

    private static void validateMfaCode(String mfaCode) {
        if (mfaCode == null || !mfaCode.matches("^\\d{6}$")) {
            throw new IllegalArgumentException("O código MFA deve conter 6 dígitos");
        }
    }

    private static byte[] randomSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        RANDOM.nextBytes(salt);
        return salt;
    }

    private static byte[] hashPassword(String password, byte[] salt) {
        char[] chars = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, salt, HASH_ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Não foi possível validar a senha", exception);
        } finally {
            spec.clearPassword();
            Arrays.fill(chars, '\0');
        }
    }

    private static byte[] hashMfaCode(String code, byte[] salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return digest.digest(code.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Não foi possível validar o segundo fator", exception);
        }
    }

    private record Account(byte[] passwordHash, byte[] passwordSalt, byte[] mfaHash, byte[] mfaSalt,
                           UserRole role, String investorId) {
    }
}
