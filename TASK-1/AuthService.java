import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collection;

/**
 * Provides salted SHA-256 password hashing and credential authentication for users.
 */
public final class AuthService {
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AuthService() {
    }

    /**
     * Creates a new User after validating username and password strength.
     *
     * @param username    login name (at least 3 non-whitespace characters)
     * @param displayName non-blank display name
     * @param rawPassword password (at least 4 characters)
     * @param role        assigned access role
     * @return newly hashed User instance
     */
    public static User createUser(String username, String displayName, String rawPassword, User.Role role) {
        if (username == null || username.trim().length() < 3 || username.trim().contains(" ")) {
            throw new IllegalArgumentException("Username must be at least 3 characters without spaces.");
        }
        if (rawPassword == null || rawPassword.length() < 4) {
            throw new IllegalArgumentException("Password must be at least 4 characters long.");
        }
        String salt = generateSalt();
        String hash = hashPassword(rawPassword, salt);
        return new User(username.trim(), displayName, role, hash, salt);
    }

    /**
     * Authenticates a username and password against a collection of registered users.
     *
     * @param username    entered username (case-insensitive)
     * @param rawPassword entered plaintext password
     * @param users       registered users
     * @return matching User if credentials are valid, or null otherwise
     */
    public static User authenticate(String username, String rawPassword, Collection<User> users) {
        if (username == null || rawPassword == null || users == null) {
            return null;
        }
        String target = username.trim();
        for (User user : users) {
            if (user.getUsername().equalsIgnoreCase(target) && verifyPassword(rawPassword, user)) {
                return user;
            }
        }
        return null;
    }

    /**
     * Verifies a plaintext password against a stored User's salted SHA-256 hash.
     *
     * @param rawPassword plaintext password attempt
     * @param user        user record
     * @return true if password matches
     */
    public static boolean verifyPassword(String rawPassword, User user) {
        if (rawPassword == null || user == null) {
            return false;
        }
        String candidateHash = hashPassword(rawPassword, user.getSalt());
        return MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                user.getPasswordHash().getBytes(StandardCharsets.UTF_8));
    }

    private static String generateSalt() {
        byte[] bytes = new byte[SALT_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String hashPassword(String password, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(Base64.getDecoder().decode(salt));
            byte[] hashed = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable in JVM.", ex);
        }
    }
}
