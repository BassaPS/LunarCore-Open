package emu.lunarcore.server.http.srtools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** PBKDF2-HMAC-SHA256 verification for unified account passwords and fallback UID-scoped SRTools credentials. */
public final class SrToolsAuth {
    public static final String ACCOUNT_HASH_PREFIX = "pbkdf2_sha256$";
    public static final int DEFAULT_ITERATIONS = 210000;
    public static final int MIN_PASSWORD_LENGTH = 4;
    public static final int MAX_PASSWORD_LENGTH = 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private SrToolsAuth() {
    }

    public static String hashAccountPassword(String password) throws GeneralSecurityException {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password length must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH);
        }
        byte[] salt = new byte[24];
        RANDOM.nextBytes(salt);
        PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, DEFAULT_ITERATIONS, 256);
        byte[] derived = null;
        try {
            derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
            return ACCOUNT_HASH_PREFIX + DEFAULT_ITERATIONS + "$"
                    + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(derived);
        } finally {
            key.clearPassword();
            if (derived != null) Arrays.fill(derived, (byte) 0);
        }
    }

    public static boolean verifyAccountPassword(String storedHash, String password) {
        if (storedHash == null || !storedHash.startsWith(ACCOUNT_HASH_PREFIX)) return false;
        if (password == null || password.isEmpty() || password.length() > MAX_PASSWORD_LENGTH) return false;
        String[] parts = storedHash.split("\\$");
        if (parts.length != 4) return false;
        try {
            int iterations = Integer.parseInt(parts[1]);
            if (iterations < 100000 || iterations > 1000000) return false;
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            if (salt.length < 16 || salt.length > 64 || expected.length != 32) return false;
            PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
            byte[] actual = null;
            try {
                actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
                return MessageDigest.isEqual(expected, actual);
            } finally {
                key.clearPassword();
                if (actual != null) Arrays.fill(actual, (byte) 0);
            }
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean verify(Path path, int uid, String password) throws IOException, GeneralSecurityException {
        if (uid <= 0 || password == null || password.isEmpty() || password.length() > 1024) return false;
        if (!Files.isRegularFile(path) || Files.size(path) > 131072) return false;
        JsonObject document = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        if (document.get("format_version").getAsInt() != 1) return false;
        for (JsonElement entry : document.getAsJsonArray("users")) {
            JsonObject user = entry.getAsJsonObject();
            if (user.get("uid").getAsInt() != uid) continue;
            int iterations = user.get("iterations").getAsInt();
            if (iterations < 100000 || iterations > 1000000) return false;
            byte[] salt = Base64.getDecoder().decode(user.get("salt").getAsString());
            byte[] expected = Base64.getDecoder().decode(user.get("password_hash").getAsString());
            if (salt.length < 16 || salt.length > 64 || expected.length != 32) return false;
            PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
            byte[] actual = null;
            try {
                actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
                return MessageDigest.isEqual(expected, actual);
            } finally {
                key.clearPassword();
                if (actual != null) Arrays.fill(actual, (byte) 0);
            }
        }
        return false;
    }
}
