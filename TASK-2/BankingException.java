/**
 * Base checked exception for all core banking domain and security violations.
 */
public class BankingException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a new banking exception with a descriptive message.
     *
     * @param message detail message explaining the failure
     */
    public BankingException(String message) {
        super(message);
    }

    /**
     * Creates a new banking exception with a descriptive message and cause.
     *
     * @param message detail message explaining the failure
     * @param cause underlying exception cause
     */
    public BankingException(String message, Throwable cause) {
        super(message, cause);
    }
}
