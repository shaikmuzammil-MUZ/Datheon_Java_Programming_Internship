/**
 * Thrown when a monetary amount, rate, or limit violates domain constraints
 * (for example, null, zero, or negative deposit/withdrawal amounts).
 */
public class InvalidAmountException extends BankingException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception describing an invalid monetary input.
     *
     * @param message detail message
     */
    public InvalidAmountException(String message) {
        super(message);
    }
}
