package com.fenglin.cloud.suite.bundle;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 语义化版本比较（版本比较不按字符串，设计 01 §3.3）。
 */
public final class SemVer implements Comparable<SemVer> {

    private static final Pattern PATTERN = Pattern.compile(
            "^(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.-]+))?$");

    private final int major;
    private final int minor;
    private final int patch;
    private final String prerelease;

    private SemVer(int major, int minor, int patch, String prerelease) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.prerelease = prerelease;
    }

    /**
     * 解析相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static SemVer parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("版本号不能为空");
        }
        Matcher matcher = PATTERN.matcher(value.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("版本号不是语义化版本：" + value);
        }
        return new SemVer(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), matcher.group(4));
    }

    /**
     * 判断相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static boolean isValid(String value) {
        return value != null && PATTERN.matcher(value.trim()).matches();
    }

    @Override
    public int compareTo(SemVer other) {
        int result = Integer.compare(major, other.major);
        if (result == 0) {
            result = Integer.compare(minor, other.minor);
        }
        if (result == 0) {
            result = Integer.compare(patch, other.patch);
        }
        if (result != 0) {
            return result;
        }
        if (prerelease == null && other.prerelease == null) {
            return 0;
        }
        if (prerelease == null) {
            return 1;
        }
        if (other.prerelease == null) {
            return -1;
        }
        String[] left = prerelease.split("\\.");
        String[] right = other.prerelease.split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            if (i >= left.length) {
                return -1;
            }
            if (i >= right.length) {
                return 1;
            }
            boolean leftNumeric = left[i].matches("\\d+");
            boolean rightNumeric = right[i].matches("\\d+");
            if (leftNumeric && rightNumeric) {
                result = Integer.compare(Integer.parseInt(left[i]), Integer.parseInt(right[i]));
            } else if (leftNumeric) {
                result = -1;
            } else if (rightNumeric) {
                result = 1;
            } else {
                result = left[i].compareTo(right[i]);
            }
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    /**
     * 版本区间表达式：{@code >=1.2.0 <2.0.0}、{@code ^1.2.0}、{@code ~1.2.0}、{@code 1.2.0}、{@code *}。
     */
    public static boolean satisfies(String version, String expression) {
        if (expression == null || expression.isBlank() || "*".equals(expression.trim())) {
            return true;
        }
        SemVer candidate = parse(version);
        String value = expression.trim();
        if (value.startsWith("^")) {
            SemVer base = parse(value.substring(1).trim());
            SemVer upper = base.major > 0
                    ? new SemVer(base.major + 1, 0, 0, null)
                    : new SemVer(0, base.minor + 1, 0, null);
            return candidate.compareTo(base) >= 0
                    && candidate.compareTo(upper) < 0;
        }
        if (value.startsWith("~")) {
            SemVer base = parse(value.substring(1).trim());
            SemVer upper = new SemVer(base.major, base.minor + 1, 0, null);
            return candidate.compareTo(base) >= 0 && candidate.compareTo(upper) < 0;
        }
        boolean evaluated = true;
        for (String token : value.split("\\s+")) {
            if (token.isBlank()) {
                continue;
            }
            evaluated = evaluated && evaluate(candidate, token);
        }
        return evaluated;
    }

    private static boolean evaluate(SemVer candidate, String token) {
        Matcher matcher = Pattern.compile("^(>=|<=|==|>|<|=)(.+)$").matcher(token);
        if (!matcher.matches()) {
            return candidate.compareTo(parse(token)) == 0;
        }
        String operator = matcher.group(1);
        SemVer base = parse(matcher.group(2).trim());
        int comparison = candidate.compareTo(base);
        return switch (operator.toLowerCase(Locale.ROOT)) {
            case ">=" -> comparison >= 0;
            case ">" -> comparison > 0;
            case "<=" -> comparison <= 0;
            case "<" -> comparison < 0;
            case "=", "==" -> comparison == 0;
            default -> throw new IllegalArgumentException("不支持的版本区间运算符：" + operator);
        };
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch + (prerelease == null ? "" : "-" + prerelease);
    }
}
