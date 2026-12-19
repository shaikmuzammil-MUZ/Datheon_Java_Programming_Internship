import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Shared monetary arithmetic, validation, and formatting utilities
 * ensuring consistent currency precision across the banking engine.
 */
public final class MoneyUtils {

    public static final int CURRENCY_SCALE = 2;
    public static final RoundingMode CURRENCY_ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");

    private MoneyUtils() {
        // Utility class
    }

    /**
     * Normalizes a monetary value to standard 2-decimal-place currency scale.
     *
     * @param amount raw monetary amount
     * @return scaled BigDecimal
     */
    public static BigDecimal scale(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(CURRENCY_SCALE, CURRENCY_ROUNDING);
        }
        return amount.setScale(CURRENCY_SCALE, CURRENCY_ROUNDING);
    }

    /**
     * Converts a double value to a scaled monetary BigDecimal safely via String representation.
     *
     * @param amount double amount
     * @return scaled BigDecimal
     */
    public static BigDecimal of(double amount) {
        if (!Double.isFinite(amount)) {
            throw new IllegalArgumentException("Amount must be finite.");
        }
        return BigDecimal.valueOf(amount).setScale(CURRENCY_SCALE, CURRENCY_ROUNDING);
    }

    /**
     * Validates that an amount is non-null and strictly greater than zero.
     *
     * @param amount amount to check
     * @param operation descriptive name of the operation
     * @return scaled positive BigDecimal
     * @throws InvalidAmountException if amount is null or &lt;= 0
     */
    public static BigDecimal requirePositive(BigDecimal amount, String operation)
            throws InvalidAmountException {
        if (amount == null) {
            throw new InvalidAmountException(operation + " amount cannot be null.");
        }
        BigDecimal scaled = scale(amount);
        if (scaled.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException(
                    operation + " amount must be greater than $0.00 (received " + format(scaled) + ").");
        }
        return scaled;
    }

    /**
     * Validates that an amount is non-null and non-negative (&gt;= 0).
     *
     * @param amount amount to check
     * @param label field label for error reporting
     * @return scaled non-negative BigDecimal
     * @throws InvalidAmountException if amount is null or negative
     */
    public static BigDecimal requireNonNegative(BigDecimal amount, String label)
            throws InvalidAmountException {
        if (amount == null) {
            throw new InvalidAmountException(label + " cannot be null.");
        }
        BigDecimal scaled = scale(amount);
        if (scaled.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException(
                    label + " cannot be negative (received " + format(scaled) + ").");
        }
        return scaled;
    }

    /**
     * Formats a monetary value in US currency style regardless of system locale.
     *
     * @param amount monetary value
     * @return formatted string such as "$1,250.00" or "-$150.00"
     */
    public static String format(BigDecimal amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(Locale.US);
        BigDecimal safe = scale(amount);
        return formatter.format(safe);
    }

    /**
     * Formats an annual decimal rate (e.g., 0.045) as a percentage string (e.g., "4.50%").
     *
     * @param annualRate decimal rate
     * @return percentage representation
     */
    public static String formatPercent(BigDecimal annualRate) {
        if (annualRate == null) {
            return "0.00%";
        }
        BigDecimal pct = annualRate.multiply(new BigDecimal("100"))
                .setScale(2, CURRENCY_ROUNDING);
        return pct.toPlainString() + "%";
    }
}
