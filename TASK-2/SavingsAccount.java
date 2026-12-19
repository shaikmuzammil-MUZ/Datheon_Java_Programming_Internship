import java.math.BigDecimal;

/**
 * Savings account supporting interest accrual and minimum balance protection.
 * Overdraft is disallowed: withdrawals cannot reduce the balance below {@code minimumBalance}.
 */
public class SavingsAccount extends Account {

    public static final BigDecimal DEFAULT_INTEREST_RATE = new BigDecimal("0.045");
    public static final BigDecimal DEFAULT_MINIMUM_BALANCE = new BigDecimal("100.00");

    private final BigDecimal minimumBalance;

    /**
     * Creates a savings account with default interest rate (4.50% APY) and minimum balance ($100.00).
     *
     * @param accountNumber unique account number
     * @param owner owning customer
     * @param initialBalance opening balance (&gt;= minimumBalance)
     * @throws InvalidAmountException if balance is below minimumBalance or negative
     */
    public SavingsAccount(String accountNumber, Customer owner, BigDecimal initialBalance)
            throws InvalidAmountException {
        this(accountNumber, owner, initialBalance, DEFAULT_INTEREST_RATE, DEFAULT_MINIMUM_BALANCE);
    }

    /**
     * Creates a savings account with custom interest rate and minimum balance rules.
     *
     * @param accountNumber unique account number
     * @param owner owning customer
     * @param initialBalance opening balance (&gt;= minimumBalance)
     * @param annualInterestRate annual interest rate as decimal (e.g., 0.045 for 4.5%)
     * @param minimumBalance minimum required balance (&gt;= 0)
     * @throws InvalidAmountException if any amount violates constraints
     */
    public SavingsAccount(
            String accountNumber,
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal annualInterestRate,
            BigDecimal minimumBalance) throws InvalidAmountException {
        super(accountNumber, owner, validateOpeningBalance(initialBalance, minimumBalance), annualInterestRate);
        this.minimumBalance = MoneyUtils.requireNonNegative(minimumBalance, "Minimum balance");
    }

    private static BigDecimal validateOpeningBalance(BigDecimal initialBalance, BigDecimal minimumBalance)
            throws InvalidAmountException {
        BigDecimal min = MoneyUtils.requireNonNegative(minimumBalance, "Minimum balance");
        BigDecimal init = MoneyUtils.requireNonNegative(initialBalance, "Initial balance");
        if (init.compareTo(min) < 0) {
            throw new InvalidAmountException(String.format(
                    "Savings opening balance (%s) cannot be less than minimum balance (%s).",
                    MoneyUtils.format(init),
                    MoneyUtils.format(min)));
        }
        return init;
    }

    @Override
    public String getAccountType() {
        return "Savings";
    }

    @Override
    public BigDecimal getAvailableFunds() {
        BigDecimal withdrawable = getBalance().subtract(minimumBalance);
        return withdrawable.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtils.scale(withdrawable)
                : MoneyUtils.scale(BigDecimal.ZERO);
    }

    @Override
    protected String getWithdrawalPolicyNote() {
        return "Minimum balance required: " + MoneyUtils.format(minimumBalance);
    }

    public BigDecimal getMinimumBalance() {
        return minimumBalance;
    }

    @Override
    public String getAccountSummary() {
        return super.getAccountSummary() + " | Min Bal: " + MoneyUtils.format(minimumBalance);
    }
}
