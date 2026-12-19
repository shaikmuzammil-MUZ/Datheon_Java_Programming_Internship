/**
 * Thrown when a requested customer or bank account cannot be found.
 */
public class AccountNotFoundException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final String identifier;

    /**
     * Creates an exception for a missing account or customer identifier.
     *
     * @param identifier missing account number or customer ID
     */
    public AccountNotFoundException(String identifier) {
        super("No matching account or customer found for identifier: " + identifier);
        this.identifier = identifier;
    }

    public String getIdentifier() {
        return identifier;
    }
}
