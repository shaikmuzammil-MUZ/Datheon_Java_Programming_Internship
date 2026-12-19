/**
 * Categorizes every financial transaction and security event captured in an account's audit trail.
 */
public enum TransactionType {
    ACCOUNT_OPENED("Account Opened"),
    DEPOSIT("Deposit"),
    WITHDRAWAL("Withdrawal"),
    OVERDRAFT_WITHDRAWAL("Overdraft Withdrawal"),
    TRANSFER_IN("Transfer In"),
    TRANSFER_OUT("Transfer Out"),
    INTEREST_CREDITED("Interest Credited"),
    FAILED_WITHDRAWAL("Failed Withdrawal"),
    FAILED_DEPOSIT("Failed Deposit"),
    FAILED_PIN("Failed PIN Check"),
    PIN_CHANGED("PIN Changed"),
    ACCOUNT_LOCKED("Security Lock"),
    ACCOUNT_UNLOCKED("Security Unlock");

    private final String label;

    TransactionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
