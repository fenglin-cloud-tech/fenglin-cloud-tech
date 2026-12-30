package com.fenglin.cloud.integration.mapping;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 写后校验表达式（设计 02 §5.1 postConditions）的最小实现。
 *
 * <p>只支持形如 {@code sum(lines.amount) == totalAmount}、{@code totalAmount >= 0}
 * 的单一比较表达式，操作数可以是字段路径、数字字面量或 {@code sum(路径)}；
 * 不引入任何通用表达式引擎。非法语法在映射校验阶段拒绝（FL140102）。</p>
 */
public final class PostConditionEvaluator {

    private PostConditionEvaluator() {
    }

    /**
     * 处理相关数据，入参依次为expression 入参。
     *
     * @param expression expression 入参
     *
     * @return 相关数据
     */
    public static boolean valid(String expression) {
        return parse(expression) != null;
    }

    /**
     * 处理相关数据，入参依次为expression 入参、target 入参。
     *
     * @param expression expression 入参
     *
     * @param target target 入参
     *
     * @return 相关数据
     */
    public static boolean evaluate(String expression, Map<String, Object> target) {
        Comparison comparison = parse(expression);
        if (comparison == null) {
            throw new MappingException("后置校验表达式非法：" + expression);
        }
        Object left = resolve(comparison.left(), target);
        Object right = resolve(comparison.right(), target);
        return compare(left, right, comparison.operator());
    }

    private static boolean compare(Object left, Object right, String operator) {
        BigDecimal leftNumber = number(left);
        BigDecimal rightNumber = number(right);
        if (leftNumber != null && rightNumber != null) {
            int result = leftNumber.compareTo(rightNumber);
            return switch (operator) {
                case "==" -> result == 0;
                case "!=" -> result != 0;
                case ">" -> result > 0;
                case ">=" -> result >= 0;
                case "<" -> result < 0;
                case "<=" -> result <= 0;
                default -> false;
            };
        }
        String leftText = left == null ? null : String.valueOf(left);
        String rightText = right == null ? null : String.valueOf(right);
        return switch (operator) {
            case "==" -> leftText != null && leftText.equals(rightText);
            case "!=" -> leftText == null ? rightText != null : !leftText.equals(rightText);
            default -> throw new MappingException("非数值字段不支持比较运算符：" + operator);
        };
    }

    private static Object resolve(Operand operand, Map<String, Object> target) {
        if (operand.sum()) {
            Object value = PathReader.read(target, operand.expression());
            if (!(value instanceof List<?> list)) {
                return BigDecimal.ZERO;
            }
            BigDecimal total = BigDecimal.ZERO;
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Object amount = map.get(operand.field());
                    BigDecimal number = number(amount);
                    if (number != null) {
                        total = total.add(number);
                    }
                }
            }
            return total;
        }
        if (operand.literal() != null) {
            return operand.literal();
        }
        return PathReader.read(target, operand.expression());
    }

    private static Comparison parse(String expression) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        for (String operator : new String[]{"==", "!=", ">=", "<=", ">", "<"}) {
            int index = expression.indexOf(operator);
            if (index > 0) {
                String left = expression.substring(0, index).trim();
                String right = expression.substring(index + operator.length()).trim();
                if (left.isEmpty() || right.isEmpty()) {
                    return null;
                }
                Operand leftOperand = operand(left);
                Operand rightOperand = operand(right);
                if (leftOperand == null || rightOperand == null) {
                    return null;
                }
                return new Comparison(leftOperand, operator, rightOperand);
            }
        }
        return null;
    }

    private static Operand operand(String text) {
        if (text.startsWith("sum(") && text.endsWith(")")) {
            String inner = text.substring(4, text.length() - 1).trim();
            int dot = inner.lastIndexOf('.');
            if (dot <= 0 || inner.startsWith("$.")) {
                return null;
            }
            return new Operand(true, inner.substring(0, dot), inner.substring(dot + 1), null);
        }
        if (text.matches("^-?\\d+(\\.\\d+)?$")) {
            return new Operand(false, null, null, new BigDecimal(text));
        }
        if (text.startsWith("$.") || text.matches("^[A-Za-z_][A-Za-z0-9_.\\[\\]]*$")) {
            return new Operand(false, text, null, null);
        }
        return null;
    }

    private static BigDecimal number(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private record Operand(boolean sum, String expression, String field, BigDecimal literal) {
    }

    private record Comparison(Operand left, String operator, Operand right) {
    }
}
