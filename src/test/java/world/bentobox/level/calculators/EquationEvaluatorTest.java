package world.bentobox.level.calculators;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.text.ParseException;

import org.junit.jupiter.api.Test;

/**
 * Test the equation evaluation
 */
class EquationEvaluatorTest {

    @Test
    void testExponentAfterFunctionCall() throws ParseException {
        assertEquals(Math.pow(Math.log(101), 2), EquationEvaluator.eval("log(100 + 1)^2"), 0.0001D);
        assertEquals(Math.log(10000), EquationEvaluator.eval("log(100^2)"), 0.0001D);
        assertEquals(0.25D, EquationEvaluator.eval("sin(30)^2"), 0.0001D);
    }

    /**
     * Test method for {@link world.bentobox.level.calculators.EquationEvaluator#eval(java.lang.String)}.
     * @throws ParseException
     */
    @Test
    void testEval() throws ParseException {
        assertEquals(4D, EquationEvaluator.eval("2+2"), 0D);
        assertEquals(0D, EquationEvaluator.eval("2-2"), 0D);
        assertEquals(1D, EquationEvaluator.eval("2/2"), 0D);
        assertEquals(4D, EquationEvaluator.eval("2*2"), 0D);
        assertEquals(8D, EquationEvaluator.eval("2+2+2+2"), 0D);
        assertEquals(5D, EquationEvaluator.eval("2.5+2.5"), 0D);
        assertEquals(1.414, EquationEvaluator.eval("sqrt(2)"), 0.001D);
        assertEquals(3.414, EquationEvaluator.eval("2 + sqrt(2)"), 0.001D);
        assertEquals(0D, EquationEvaluator.eval("sin(0)"), 0.1D);
        assertEquals(1D, EquationEvaluator.eval("cos(0)"), 0.1D);
        assertEquals(0D, EquationEvaluator.eval("tan(0)"), 0.1D);
        assertEquals(0D, EquationEvaluator.eval("log(1)"), 0.1D);
        assertEquals(27D, EquationEvaluator.eval("3^3"), 0.D);
        assertEquals(84.70332D, EquationEvaluator.eval("3^3 + 2 + 2.65 * (3 / 4) - sin(45) * log(10) + 55.344"),
                0.0001D);
    
    }

    private static void assertInvalid(String equation) {
        assertThrows(ParseException.class, () -> EquationEvaluator.eval(equation), equation);
    }

    @Test
    void testMissingClosingBracket() {
        assertInvalid("(2 + 3");
        assertInvalid("log(100");
        assertInvalid("3 * sqrt((4 + 5)");
        assertInvalid("(2 3)");
    }

    @Test
    void testUnexpectedInput() {
        assertInvalid("2 + 3)");
        assertInvalid("()");
        assertInvalid("2 +");
        assertInvalid("2 $ 3");
        assertInvalid("abs(2)");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    void testInvalidNumberIsParseException() {
        assertInvalid("1.2.3");
        assertInvalid("2 * .");
    }

    @Test
    void testEndOfFormulaMessageIsReadable() {
        ParseException e = assertThrows(ParseException.class, () -> EquationEvaluator.eval("2 +"));
        assertEquals("Unexpected end of formula at position 3 in: 2 +", e.getMessage());
    }

    @Test
    void testWhitespace() throws ParseException {
        assertEquals(5D, EquationEvaluator.eval(" 2\t+\n3 "), 0D);
        assertEquals(3D, EquationEvaluator.eval("sqrt ( 9 )"), 0D);
    }

    @Test
    void testPrecedence() throws ParseException {
        assertEquals(14D, EquationEvaluator.eval("2 + 3 * 4"), 0D);
        assertEquals(20D, EquationEvaluator.eval("(2 + 3) * 4"), 0D);
        assertEquals(1D, EquationEvaluator.eval("8 / 4 / 2"), 0D);
        assertEquals(18D, EquationEvaluator.eval("2 * 3^2"), 0D);
        // Powers are worked out from right to left
        assertEquals(512D, EquationEvaluator.eval("2^3^2"), 0D);
        // Powers go before a minus sign
        assertEquals(-4D, EquationEvaluator.eval("-2^2"), 0D);
        assertEquals(4D, EquationEvaluator.eval("(-2)^2"), 0D);
        assertEquals(0.5D, EquationEvaluator.eval("2^-1"), 0D);
        assertEquals(0.0625D, EquationEvaluator.eval("2^-2^2"), 0D);
        assertEquals(5D, EquationEvaluator.eval("2--3"), 0D);
        // Functions
        assertEquals(2D, EquationEvaluator.eval("sqrt 4"), 0D);
        assertEquals(2D, EquationEvaluator.eval("sqrt(sqrt(16))"), 0D);
        assertEquals(-9D, EquationEvaluator.eval("-sqrt(9)^2"), 0D);
    }

    @Test
    void testEvalLevel() throws ParseException {
        assertEquals(12L, EquationEvaluator.evalLevel("blocks / level_cost", 1299, 100, 1));
        assertEquals(-12L, EquationEvaluator.evalLevel("blocks / level_cost", -1299, 100, 1));
        assertEquals(3L, EquationEvaluator.evalLevel("blocks / level_cost / island_members", 1299, 100, 4));
        assertEquals(12L, EquationEvaluator.evalLevel("blocks / level_cost / island_members", 1299, 100, 0));
        // Points below zero must not raise the level
        assertEquals(-25L, EquationEvaluator.evalLevel("blocks^2", -5, 100, 1));
        assertThrows(ParseException.class, () -> EquationEvaluator.evalLevel(null, 1, 100, 1));
    }

    @Test
    void testEvalLevelWhereFormulaHasNoValue() throws ParseException {
        assertEquals(0L, EquationEvaluator.evalLevel("log(blocks)", 0, 100, 1));
        assertEquals(0L, EquationEvaluator.evalLevel("log(blocks)", -1, 100, 1));
        assertEquals(0L, EquationEvaluator.evalLevel("sqrt(blocks)", -1, 100, 1));
        // Too big for a long
        assertEquals(Long.MAX_VALUE, EquationEvaluator.evalLevel("2^blocks", 5000, 100, 1));
    }
}
