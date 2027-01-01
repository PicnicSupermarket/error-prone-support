package tech.picnic.errorprone.refaster.annotation;

import com.google.errorprone.BugPattern.SeverityLevel;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Describes the severity of a Refaster rule or group of Refaster rules.
 *
 * <p>In the absence of this annotation, Refaster rules have the default severity of the {@code
 * Refaster} bug checker. Annotations on nested classes override the severity associated with any
 * enclosing class.
 *
 * <p>Error Prone severity flags apply to each Refaster rule as if it were a separate check with the
 * annotated severity as its default. So {@code -Xep:Refaster:WARN} overrides the severity of all
 * Refaster rules, while {@code -XepAllErrorsAsWarnings} affects only {@code ERROR}-level rules.
 * However, as these flags also apply to the {@code Refaster} bug checker itself, some combinations
 * disable all Refaster rules at once. For example, {@code -XepAllSuggestionsAsWarnings
 * -XepDisableAllWarnings} disables even {@code ERROR}-level rules. Likewise, {@code
 * -XepDisableWarningsInGeneratedCode} disables all Refaster rules in generated code, unless the
 * {@code Refaster} bug checker itself has severity {@code ERROR}.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface Severity {
  /**
   * The expected severity of any match of the annotated Refaster rule(s).
   *
   * @return An Error Prone severity level.
   */
  SeverityLevel value();
}
