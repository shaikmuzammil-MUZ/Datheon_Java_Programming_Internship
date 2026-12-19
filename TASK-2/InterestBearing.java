import java.math.BigDecimal;

/**
 * Contract for bank accounts capable of computing and crediting periodic interest.
 */
public interface InterestBearing {

    /**
     * Returns the configured annual interest rate as a decimal fraction (e.g., 0.045 for 4.5% APY).
     *
     * @return annual interest rate
     */
    BigDecimal getAnnualInterestRate();

    /**
     * Computes interest accrued for a single monthly period without mutating the balance.
     *
     * @return accrued interest for 1 month
     */
    BigDecimal calculateInterest();

    /**
     * Computes interest accrued over a given number of monthly compounding periods.
     *
     * @param months number of months (&gt;= 1)
     * @return total accrued interest
     * @throws InvalidAmountException if months &lt;= 0
     */
    BigDecimal calculateInterest(int months) throws InvalidAmountException;

    /**
     * Computes and credits 1 month of accrued interest to the account balance.
     *
     * @return amount credited
     */
    BigDecimal applyInterest();

    /**
     * Computes and credits {@code months} periods of accrued interest to the account balance.
     *
     * @param months number of monthly periods (&gt;= 1)
     * @return total interest credited
     * @throws InvalidAmountException if months &lt;= 0
     */
    BigDecimal applyInterest(int months) throws InvalidAmountException;
}
