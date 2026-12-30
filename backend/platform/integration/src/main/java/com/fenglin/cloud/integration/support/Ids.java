package com.fenglin.cloud.integration.support;

import java.security.SecureRandom;

/**
 * 时间有序主键（ULID 风格，Crockford Base32，26 位），与设计 02 §10、
 * contracts/README §2.3 的 VARCHAR(40) 业务主键约定一致。
 */
public final class Ids {

    private static final char[] ALPHABET =
            "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    /**
     * 处理相关数据，入参依次为prefix 入参。
     *
     * @param prefix prefix 入参
     *
     * @return 相关数据
     */
    public static String newId(String prefix) {
        char[] value = new char[26];
        encode(System.currentTimeMillis(), value, 0, 10);
        encodeRandom(value, 10, 16);
        return prefix + new String(value);
    }

    private static void encode(long number, char[] out, int offset, int length) {
        for (int i = length - 1; i >= 0; i--) {
            out[offset + i] = ALPHABET[(int) (number & 0x1f)];
            number >>>= 5;
        }
    }

    private static void encodeRandom(char[] out, int offset, int length) {
        for (int i = 0; i < length; i++) {
            out[offset + i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
    }
}
