/**
 * Represents an authenticated application user with role-based permissions.
 */
public final class User {
    public enum Role {
        ADMIN,
        TEACHER
    }

    private final String username;
    private final String displayName;
    private final Role role;
    private final String passwordHash;
    private final String salt;

    /**
     * Constructs an immutable User record.
     *
     * @param username     unique login username
     * @param displayName  human-readable display name
     * @param role         access role (ADMIN or TEACHER)
     * @param passwordHash Base64-encoded salted SHA-256 hash
     * @param salt         Base64-encoded random salt
     */
    public User(String username, String displayName, Role role, String passwordHash, String salt) {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be blank.");
        }
        if (displayName == null || displayName.trim().isEmpty()) {
            throw new IllegalArgumentException("Display name cannot be blank.");
        }
        if (role == null) {
            throw new IllegalArgumentException("User role cannot be null.");
        }
        if (passwordHash == null || passwordHash.isEmpty() || salt == null || salt.isEmpty()) {
            throw new IllegalArgumentException("Password hash and salt must not be empty.");
        }
        this.username = username.trim();
        this.displayName = displayName.trim();
        this.role = role;
        this.passwordHash = passwordHash;
        this.salt = salt;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Role getRole() {
        return role;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    @Override
    public String toString() {
        return String.format("%s (%s - %s)", displayName, username, role);
    }
}
