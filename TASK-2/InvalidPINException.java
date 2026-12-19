/**
 * Thrown when PIN verification fails due to an incorrect or malformed PIN.
 */
public class InvalidPINException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final int remainingAttempts;
    private final boolean accountLocked;

    /**
     * Creates an exception indicating a failed PIN verification attempt.
     *
     * @param message descriptive error message
     * @param remainingAttempts number of attempts left before lockout
     * @param accountLocked whether this attempt triggered an account lock
     */
    public InvalidPINException(String message, int remainingAttempts, boolean accountLocked) {
        super(message);
        this.remainingAttempts = Math.max(0, remainingAttempts);
        this.accountLocked = accountLocked;
    }

    /**
     * Creates an exception without attempt tracking (e.g., invalid PIN format).
     *
     * @param message descriptive error message
     */
    public InvalidPINException(String message) {
        this(message, 0, false);
    }

    public int getRemainingAttempts() {
        return remainingAttempts;
    }

    public boolean isAccountLocked() {
        return accountLocked;
    }
}
