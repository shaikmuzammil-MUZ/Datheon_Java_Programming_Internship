import java.math.BigDecimal;

/**
 * Thrown when a withdrawal or transfer exceeds an account's available funds
 * (including any applicable overdraft limit or respecting minimum balance rules).
 */
public class InsufficientFundsException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final String accountNumber;
    private final BigDecimal requestedAmount;
    private final BigDecimal availableAmount;

    /**
     * Creates an exception describing a rejected withdrawal or debit.
     *
     * @param accountNumber target account identifier
     * @param requestedAmount attempted debit amount
     * @param availableAmount maximum amount currently available to withdraw
     */
    public InsufficientFundsException(
            String accountNumber,
            BigDecimal requestedAmount,
            BigDecimal availableAmount) {
        super(String.format(
                "Insufficient funds in account %s: requested %s, available %s.",
                accountNumber,
                MoneyUtils.format(requestedAmount),
                MoneyUtils.format(availableAmount)));
        this.accountNumber = accountNumber;
        this.requestedAmount = MoneyUtils.scale(requestedAmount);
        this.availableAmount = MoneyUtils.scale(availableAmount);
    }

    /**
     * Creates an exception with a custom message and financial metadata.
     *
     * @param message custom error detail
     * @param accountNumber target account identifier
     * @param requestedAmount attempted debit amount
     * @param availableAmount maximum amount currently available to withdraw
     */
    public InsufficientFundsException(
            String message,
            String accountNumber,
            BigDecimal requestedAmount,
            BigDecimal availableAmount) {
        super(message);
        this.accountNumber = accountNumber;
        this.requestedAmount = MoneyUtils.scale(requestedAmount);
        this.availableAmount = MoneyUtils.scale(availableAmount);
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public BigDecimal getAvailableAmount() {
        return availableAmount;
    }
}
