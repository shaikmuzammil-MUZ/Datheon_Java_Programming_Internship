import java.util.Objects;

/**
 * Represents a course with a validated name and credit weight for weighted GPA calculation.
 */
public final class Course {
    public static final double DEFAULT_CREDITS = 3.0;
    public static final double MIN_CREDITS = 0.5;
    public static final double MAX_CREDITS = 20.0;

    private final String name;
    private double credits;

    /**
     * Creates a course with validated name and credit weight.
     *
     * @param name    non-blank course name
     * @param credits credit hours in [0.5, 20.0]
     */
    public Course(String name, double credits) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Course name cannot be blank.");
        }
        this.name = name.trim();
        setCredits(credits);
    }

    public String getName() {
        return name;
    }

    public double getCredits() {
        return credits;
    }

    /**
     * Updates the credit weight after validating bounds.
     *
     * @param credits credit weight in [0.5, 20.0]
     */
    public void setCredits(double credits) {
        if (Double.isNaN(credits) || Double.isInfinite(credits)
                || credits < MIN_CREDITS || credits > MAX_CREDITS) {
            throw new IllegalArgumentException(String.format(
                    "Course credits must be between %.1f and %.1f (received: %.2f).",
                    MIN_CREDITS, MAX_CREDITS, credits));
        }
        this.credits = credits;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Course)) {
            return false;
        }
        Course other = (Course) o;
        return name.equalsIgnoreCase(other.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name.toLowerCase());
    }

    @Override
    public String toString() {
        return String.format("%s (%.1f cr)", name, credits);
    }
}
