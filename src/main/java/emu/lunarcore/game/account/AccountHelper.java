package emu.lunarcore.game.account;

import java.security.GeneralSecurityException;
import java.util.Locale;

import emu.lunarcore.LunarCore;
import emu.lunarcore.server.http.srtools.SrToolsAuth;

/**
 * Helper class for handling account related stuff
 */
public class AccountHelper {

    public static Account findByUsernameOrEmail(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return null;
        }
        String trimmed = identifier.trim();
        Account exact = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", trimmed);
        if (exact != null) {
            return exact;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        Account byEmail = LunarCore.getAccountDatabase().getObjectByField(Account.class, "email", lower);
        if (byEmail != null) {
            return byEmail;
        }
        return LunarCore.getAccountDatabase().getObjects(Account.class)
                .filter(a -> (a.getUsername() != null && a.getUsername().equalsIgnoreCase(trimmed))
                        || (a.getRegisteredEmail() != null && a.getRegisteredEmail().equalsIgnoreCase(lower)))
                .findFirst()
                .orElse(null);
    }

    public static boolean existsByUsernameIgnoreCase(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        String trimmed = username.trim();
        if (LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", trimmed) != null) {
            return true;
        }
        return LunarCore.getAccountDatabase().getObjects(Account.class)
                .anyMatch(a -> a.getUsername() != null && a.getUsername().equalsIgnoreCase(trimmed));
    }

    public static boolean existsByEmailIgnoreCase(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String lower = email.trim().toLowerCase(Locale.ROOT);
        if (LunarCore.getAccountDatabase().getObjectByField(Account.class, "email", lower) != null) {
            return true;
        }
        return LunarCore.getAccountDatabase().getObjects(Account.class)
                .anyMatch(a -> a.getRegisteredEmail() != null && a.getRegisteredEmail().equalsIgnoreCase(lower));
    }

    public static Account createAccount(String username, String password, int reservedUid) {
        return createRegisteredAccount(username, null, password, reservedUid);
    }

    public static Account createRegisteredAccount(String username, String email, String password, int reservedUid) {
        if (existsByUsernameIgnoreCase(username)) {
            return null;
        }
        if (email != null && !email.isBlank() && existsByEmailIgnoreCase(email)) {
            return null;
        }

        Account account = new Account(username.trim());
        account.setEmail(email);
        account.setReservedPlayerUid(reservedUid);
        if (password != null && !password.isEmpty()) {
            try {
                account.setPasswordHash(SrToolsAuth.hashAccountPassword(password));
                return account;
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("Could not hash account password", e);
            }
        }
        account.save();

        return account;
    }

    public static void setAccountPassword(Account account, String rawPassword) {
        if (account == null) {
            throw new IllegalArgumentException("Account is required");
        }
        try {
            account.setPasswordHash(SrToolsAuth.hashAccountPassword(rawPassword));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not hash account password", e);
        }
    }
    
    public static boolean deleteAccount(String username) {
        Account account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", username);

        if (account == null) {
            return false;
        }
        
        // Delete the player too
        // IMPORTANT: This will only delete the player from the current game server
        if (LunarCore.getGameServer() != null) {
            LunarCore.getGameServer().deletePlayer(account.getUid());
        }
        
        // Delete the account first
        return LunarCore.getAccountDatabase().delete(account);
    }
    
}
