import com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator
import com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.CalcError
import com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.Outcome
import com.abulkhair.wealthlab.domain.calc.InlineExpression
import org.junit.Assert
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode

/** M29 — inline calculator: decimal-only arithmetic, correct precedence, Arabic input, honest errors. */
class CalcTest {

    /** Compare numerically: 80, 80.0 and 8E+1 are the same money value. */
    private fun value(expr: String): BigDecimal {
        val o = ExpressionEvaluator.evaluate(expr)
        Assert.assertTrue("$expr should evaluate: $o", o is Outcome.Ok)
        return (o as Outcome.Ok).result.value
    }

    private fun assertValue(expected: String, expr: String) {
        val v = value(expr)
        Assert.assertEquals("$expr => $v", 0, BigDecimal(expected).compareTo(v))
    }

    private fun error(expr: String): CalcError {
        val o = ExpressionEvaluator.evaluate(expr)
        Assert.assertTrue("$expr should fail: $o", o is Outcome.Failed)
        return (o as Outcome.Failed).error
    }

    @Test
    fun basicArithmetic() {
        assertValue("80", "(50+30)")
        assertValue("975", "(250+75)*3")
        assertValue("60", "100-40")
        assertValue("12", "144/12")
        assertValue("7", "2+10/2")
    }

    @Test
    fun precedenceAndAssociativity() {
        // × ÷ bind tighter than + −
        assertValue("14", "2+3*4")
        assertValue("20", "2*3+4*3.5")
        // left-associative: 8-3-2 = 3, 8/4/2 = 1
        assertValue("3", "8-3-2")
        assertValue("1", "8/4/2")
        // nested parentheses
        assertValue("9", "((1+2)*(2+1))")
        // unary minus
        assertValue("-5", "-5")
        assertValue("5", "-(2+3)*-1")
        assertValue("-2", "3+-5")
    }

    @Test
    fun easternDigitsAndArabicSeparators() {
        assertValue("750", "(٥٠٠+٢٥٠)")
        // ÷ and × glyphs from an Arabic keyboard
        assertValue("250", "(٥٠٠+٢٥٠)÷٣")
        assertValue("6", "٢×٣")
        // Arabic decimal separator ٫
        assertValue("2.50", "١٫٥٠+١")
        // Western decimal point, thousands grouping with ،
        assertValue("12500.50", "١٢،٥٠٠٫٥٠")
        assertValue("12500.50", "12,500.50")
    }

    @Test
    fun percents() {
        // a bare percentage is a fraction
        assertValue("0.5", "50%")
        // percent of the left operand, like a pocket calculator: 200 + 10% = 220
        assertValue("220", "200+10%")
        assertValue("180", "200-10%")
        // percent inside a term still multiplies normally
        assertValue("30", "300*10%")
    }

    @Test
    fun moneyRoundingHappensOnceAtTheEnd() {
        // 10/3 = 3.333... ; ×3 back must round to 10.00 minor units, never 9.99 — intermediate steps
        // are never rounded to money, only the final value is
        val back = (ExpressionEvaluator.evaluate("10/3*3") as Outcome.Ok).result.minorUnits(2)
        Assert.assertEquals(1000L, back)
        val minor = (ExpressionEvaluator.evaluate("10/3*3") as Outcome.Ok).result.minorUnits(2)
        Assert.assertEquals(1000L, minor)
        // HALF_UP at the boundary
        Assert.assertEquals(1L, (ExpressionEvaluator.evaluate("0.005") as Outcome.Ok).result.minorUnits(2))
        // grams scale (gold, 3 dp)
        Assert.assertEquals(2500L, (ExpressionEvaluator.evaluate("2.5") as Outcome.Ok).result.minorUnits(3))
    }

    @Test
    fun errorsAreValuesNotCrashes() {
        Assert.assertEquals(CalcError.EMPTY, error("   "))
        Assert.assertEquals(CalcError.DIVIDE_BY_ZERO, error("5/0"))
        Assert.assertEquals(CalcError.DIVIDE_BY_ZERO, error("5/(2-2)"))
        Assert.assertEquals(CalcError.UNBALANCED, error("(5+3"))
        Assert.assertEquals(CalcError.TRAILING_OPERATOR, error("5+"))
        Assert.assertEquals(CalcError.MALFORMED, error("5++*3"))
        Assert.assertEquals(CalcError.MALFORMED, error("abc"))
        Assert.assertEquals(CalcError.TOO_LONG, error("1+".repeat(90) + "1"))
        // every error key is a real i18n key
        CalcError.entries.forEach { Assert.assertTrue(it.key.startsWith("calc_err_")) }
    }

    @Test
    fun previewAndApplyHelpers() {
        Assert.assertEquals("80.00", ExpressionEvaluator.preview("(50+30)"))
        Assert.assertNull(ExpressionEvaluator.preview("50/0"))
        val (minor, err) = ExpressionEvaluator.applyMinor("(50+30)")
        Assert.assertEquals(8000L, minor)
        Assert.assertNull(err)
        val (none, err2) = ExpressionEvaluator.applyMinor("(50+")
        Assert.assertNull(none)
        Assert.assertEquals(CalcError.UNBALANCED, err2)
    }

    @Test
    fun quickEntryReadsAnInlineExpression() {
        // the example straight out of the prompt: «صرفت (50+30) خضروات» -> 80 EGP
        val found = InlineExpression.extract("صرفت (50+30) خضروات")
        Assert.assertNotNull(found)
        Assert.assertEquals(8000L, found!!.amountMinor)
        Assert.assertEquals("(50+30)", found.expression)
        Assert.assertTrue(found.rest.contains("خضروات"))
        Assert.assertTrue(found.rest.contains("صرفت"))

        // Eastern digits inside the expression
        val ar = InlineExpression.extract("دفعت (٥٠٠+٢٥٠) إيجار")
        Assert.assertEquals(75000L, ar!!.amountMinor)

        // a plain amount keeps working and is NOT treated as an expression
        Assert.assertNull(InlineExpression.extract("صرفت 80 خضروات"))
        // words with digits are not mangled
        Assert.assertNull(InlineExpression.extract("شقة 3 غرف"))
    }
}
