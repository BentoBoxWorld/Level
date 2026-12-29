package world.bentobox.level.calculators;

import java.text.ParseException;

/**
 * Utility class to evaluate equations
 */
public class EquationEvaluator {

    private static class Parser {
        private final String input;
        private int pos = -1;
        private int currentChar;

        @SuppressWarnings("unused")
        private Parser() {
            throw new IllegalStateException("Utility class");
        }

        public Parser(String input) {
            this.input = input;
            moveToNextChar();
        }

        private void moveToNextChar() {
            currentChar = (++pos < input.length()) ? input.charAt(pos) : -1;
        }

        private boolean tryToEat(int charToEat) {
            while (Character.isWhitespace(currentChar)) {
                moveToNextChar();
            }
            if (currentChar == charToEat) {
                moveToNextChar();
                return true;
            }
            return false;
        }

        public double evaluate() throws ParseException {
            double result = parseExpression();
            if (pos < input.length()) {
                throw unexpected(pos);
            }
            return result;
        }

        private ParseException unexpected(int position) {
            String found = currentChar == -1 ? "end of formula" : "character '" + (char) currentChar + "'";
            return new ParseException("Unexpected " + found + " at position " + position + " in: " + input, position);
        }

        private double parseExpression() throws ParseException {
            double result = parseTerm();
            while (true) {
                if (tryToEat('+')) {
                    result += parseTerm();
                } else if (tryToEat('-')) {
                    result -= parseTerm();
                } else {
                    return result;
                }
            }
        }

        private double parseParenthesizedExpression() throws ParseException {
            double result = parseExpression();
            if (!tryToEat(')')) {
                throw new ParseException("Missing closing bracket at position " + pos + " in: " + input, pos);
            }
            return result;
        }

        private double parseFactor() throws ParseException {
            if (tryToEat('+')) {
                return parseFactor(); // unary plus
            }
            if (tryToEat('-')) {
                return -parseFactor(); // unary minus
            }
            double x;
            int startPos = this.pos;
            if (tryToEat('(')) { // parentheses
                x = parseParenthesizedExpression();
            } else if ((currentChar >= '0' && currentChar <= '9') || currentChar == '.') { // numbers
                while ((currentChar >= '0' && currentChar <= '9') || currentChar == '.') {
                    moveToNextChar();
                }
                String number = input.substring(startPos, this.pos);
                try {
                    x = Double.parseDouble(number);
                } catch (NumberFormatException e) {
                    // e.g. 1.2.3 - callers only expect to handle ParseException
                    throw new ParseException("Invalid number: " + number, startPos);
                }
            } else if (currentChar >= 'a' && currentChar <= 'z') { // functions
                while (currentChar >= 'a' && currentChar <= 'z') {
                    moveToNextChar();
                }
                String func = input.substring(startPos, this.pos);
                x = tryToEat('(') ? parseParenthesizedExpression() : parseFactor();
                x = switch (func) {
                case "sqrt" -> Math.sqrt(x);
                case "sin" -> Math.sin(Math.toRadians(x));
                case "cos" -> Math.cos(Math.toRadians(x));
                case "tan" -> Math.tan(Math.toRadians(x));
                case "log" -> Math.log(x);
                default -> throw new ParseException("Unknown function: " + func, startPos);
                };
            } else {
                throw unexpected(startPos);
            }

            if (tryToEat('^')) {
                x = Math.pow(x, parseFactor()); // exponentiation
            }

            return x;
        }

        private double parseTerm() throws ParseException {
            double x = parseFactor();
            for (;;) {
                if (tryToEat('*'))
                    x *= parseFactor(); // multiplication
                else if (tryToEat('/'))
                    x /= parseFactor(); // division
                else
                    return x;
            }
        }

    }

    /**
     * Evaluate an equation
     * @param equation - equation to evaluate
     * @return result, which may be infinite or not a number
     * @throws ParseException if the equation is missing or is not valid
     */
    public static double eval(final String equation) throws ParseException {
        if (equation == null) {
            throw new ParseException("No formula", 0);
        }
        return new Parser(equation).evaluate();
    }

    /**
     * Evaluate the level formula from the config.
     * <p>
     * Values are pasted into the formula as text, so a negative number of blocks keeps its
     * sign when raised to a power: blocks^2 is -25 when blocks is -5. This keeps the level
     * going down as points are lost.
     * @param formula - formula that may use blocks, level_cost and island_members
     * @param blocks - number of points
     * @param levelCost - level cost
     * @param islandMembers - number of island members. Less than 1 is treated as 1 so it is safe to divide by
     * @return level. This is 0 where the formula has no value, e.g. the log or square root of a
     *         negative number, or the log of zero.
     * @throws ParseException if the formula is missing or is not valid
     */
    public static long evalLevel(final String formula, long blocks, long levelCost, int islandMembers)
            throws ParseException {
        if (formula == null) {
            throw new ParseException("No formula", 0);
        }
        double level = eval(formula.replace("island_members", String.valueOf(Math.max(1, islandMembers)))
                .replace("blocks", String.valueOf(blocks))
                .replace("level_cost", String.valueOf(levelCost)));
        // The cast turns NaN into 0, but negative infinity, i.e. log(0), into Long.MIN_VALUE
        return level == Double.NEGATIVE_INFINITY ? 0L : (long) level;
    }

}
