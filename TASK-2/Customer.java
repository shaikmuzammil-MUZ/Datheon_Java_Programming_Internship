import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Models a bank customer with salted SHA-256 PIN verification, brute-force lockout protection,
 * and ownership of one or more checking/savings accounts.
 */
public class Customer {

    public static final int MAX_PIN_ATTEMPTS = 3;
    private static final String PIN_REGEX = "\\d{4,6}";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final String customerId;
    private final String fullName;
    private String email;
    private String phone;

    private byte[] pinSalt;
    private byte[] pinHash;
    private int failedPinAttempts;
    private boolean locked;

    private final List<Account> accounts;

    /**
     * Constructs a new bank customer with a securely hashed PIN.
     *
     * @param customerId unique customer identifier (e.g., "CUST-1001")
     * @param fullName customer's full name
     * @param email contact email address
     * @param phone contact phone number
     * @param rawPin initial 4-to-6 digit numeric PIN
     * @throws InvalidPINException if the PIN does not meet format requirements
     */
    public Customer(String customerId, String fullName, String email, String phone, String rawPin)
            throws InvalidPINException {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("Customer ID cannot be blank.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Customer full name cannot be blank.");
        }
        validatePinFormat(rawPin);

        this.customerId = customerId.trim();
        this.fullName = fullName.trim();
        this.email = email == null ? "" : email.trim();
        this.phone = phone == null ? "" : phone.trim();
        this.accounts = new ArrayList<>();
        this.failedPinAttempts = 0;
        this.locked = false;

        setHashedPin(rawPin);
    }

    /**
     * Verifies the provided PIN against the stored salted SHA-256 hash.
     * Tracks failed attempts and locks the customer profile after {@link #MAX_PIN_ATTEMPTS} failures.
     *
     * @param rawPin candidate PIN supplied by the user
     * @throws AccountLockedException if the customer profile is already locked
     * @throws InvalidPINException if the PIN is invalid or incorrect
     */
    public void verifyPin(String rawPin) throws AccountLockedException, InvalidPINException {
        if (locked) {
            recordSecurityEventAcrossAccounts(
                    TransactionType.FAILED_PIN,
                    TransactionStatus.FAILED,
                    "Blocked authentication attempt while customer profile is locked.");
            throw new AccountLockedException(customerId);
        }

        if (rawPin == null || !rawPin.matches(PIN_REGEX)) {
            handleFailedPinAttempt("Malformed PIN entered.");
            return;
        }

        byte[] candidateHash = hashPin(rawPin, pinSalt);
        if (!MessageDigest.isEqual(pinHash, candidateHash)) {
            handleFailedPinAttempt("Incorrect PIN entered.");
            return;
        }

        failedPinAttempts = 0;
    }

    private void handleFailedPinAttempt(String reason) throws InvalidPINException {
        failedPinAttempts++;
        int remaining = MAX_PIN_ATTEMPTS - failedPinAttempts;

        if (remaining <= 0) {
            locked = true;
            recordSecurityEventAcrossAccounts(
                    TransactionType.FAILED_PIN,
                    TransactionStatus.FAILED,
                    reason + " 0 attempts remaining.");
            recordSecurityEventAcrossAccounts(
                    TransactionType.ACCOUNT_LOCKED,
                    TransactionStatus.FAILED,
                    "Profile locked after " + MAX_PIN_ATTEMPTS + " consecutive failed PIN attempts.");
            throw new InvalidPINException(
                    "Invalid PIN. Security lock activated after " + MAX_PIN_ATTEMPTS
                            + " consecutive failed attempts.",
                    0,
                    true);
        }

        recordSecurityEventAcrossAccounts(
                TransactionType.FAILED_PIN,
                TransactionStatus.FAILED,
                reason + " " + remaining + " attempt(s) remaining.");
        throw new InvalidPINException(
                "Invalid PIN. " + remaining + " attempt(s) remaining before security lock.",
                remaining,
                false);
    }

    /**
     * Changes the customer's PIN after verifying the current PIN.
     *
     * @param currentPin current active PIN
     * @param newPin replacement 4-to-6 digit numeric PIN
     * @throws AccountLockedException if the profile is locked
     * @throws InvalidPINException if the current PIN fails verification or the new PIN is invalid
     */
    public void changePin(String currentPin, String newPin)
            throws AccountLockedException, InvalidPINException {
        verifyPin(currentPin);
        validatePinFormat(newPin);
        if (currentPin.equals(newPin)) {
            throw new InvalidPINException("New PIN must be different from the current PIN.");
        }
        setHashedPin(newPin);
        recordSecurityEventAcrossAccounts(
                TransactionType.PIN_CHANGED,
                TransactionStatus.SUCCESS,
                "Customer PIN updated successfully.");
    }

    /**
     * Resets the brute-force lock and failed attempt counter (administrative operation).
     */
    public void unlock() {
        boolean wasLocked = this.locked;
        this.locked = false;
        this.failedPinAttempts = 0;
        if (wasLocked) {
            recordSecurityEventAcrossAccounts(
                    TransactionType.ACCOUNT_UNLOCKED,
                    TransactionStatus.SUCCESS,
                    "Security lock cleared by administrator.");
        }
    }

    /**
     * Attaches an owned account to this customer profile.
     *
     * @param account account belonging to this customer
     */
    void attachAccount(Account account) {
        Objects.requireNonNull(account, "Account cannot be null.");
        if (account.getOwner() != this) {
            throw new IllegalArgumentException("Account owner mismatch for " + account.getAccountNumber());
        }
        boolean exists = accounts.stream()
                .anyMatch(a -> a.getAccountNumber().equalsIgnoreCase(account.getAccountNumber()));
        if (!exists) {
            accounts.add(account);
        }
    }

    /**
     * Finds one of this customer's accounts by account number (case-insensitive).
     *
     * @param accountNumber target account number
     * @return matching Account
     * @throws AccountNotFoundException if this customer does not own the requested account
     */
    public Account getAccount(String accountNumber) throws AccountNotFoundException {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new AccountNotFoundException(String.valueOf(accountNumber));
        }
        return accounts.stream()
                .filter(a -> a.getAccountNumber().equalsIgnoreCase(accountNumber.trim()))
                .findFirst()
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }

    /**
     * Computes the aggregate balance across all accounts held by this customer.
     *
     * @return total balance across all accounts
     */
    public BigDecimal getTotalBalance() {
        BigDecimal total = BigDecimal.ZERO;
        for (Account account : accounts) {
            total = total.add(account.getBalance());
        }
        return MoneyUtils.scale(total);
    }

    private void recordSecurityEventAcrossAccounts(
            TransactionType type,
            TransactionStatus status,
            String description) {
        for (Account account : accounts) {
            account.recordSecurityEvent(type, status, description);
        }
    }

    private static void validatePinFormat(String pin) throws InvalidPINException {
        if (pin == null || !pin.matches(PIN_REGEX)) {
            throw new InvalidPINException("PIN must consist of 4 to 6 numeric digits.");
        }
    }

    private void setHashedPin(String rawPin) {
        byte[] salt = new byte[16];
        SECURE_RANDOM.nextBytes(salt);
        this.pinSalt = salt;
        this.pinHash = hashPin(rawPin, salt);
    }

    private static byte[] hashPin(String rawPin, byte[] salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return digest.digest(rawPin.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable in JVM.", ex);
        }
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? "" : email.trim();
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone == null ? "" : phone.trim();
    }

    public int getFailedPinAttempts() {
        return failedPinAttempts;
    }

    public int getRemainingPinAttempts() {
        return Math.max(0, MAX_PIN_ATTEMPTS - failedPinAttempts);
    }

    public boolean isLocked() {
        return locked;
    }

    public List<Account> getAccounts() {
        return Collections.unmodifiableList(accounts);
    }

    @Override
    public String toString() {
        return String.format("Customer[%s | %s | Accounts: %d | Status: %s]",
                customerId,
                fullName,
                accounts.size(),
                locked ? "LOCKED" : "ACTIVE");
    }
}
