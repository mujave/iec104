package com.github.mujave.iec104.gui;

import cn.hutool.core.util.HexUtil;

/**
 * 十六进制报文格式化工具。
 */
public final class HexUtils {

    private HexUtils() {
    }

    /** 去除空格、0x 前缀、逗号、换行，并转大写 */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.replaceAll("(?i)0x", "")
                .replaceAll("[\\s,;:_-]+", "")
                .toUpperCase();
    }

    public static byte[] decode(String input) {
        String hex = normalize(input);
        if (hex.isEmpty()) {
            throw new IllegalArgumentException("十六进制内容为空");
        }
        if ((hex.length() & 1) != 0) {
            throw new IllegalArgumentException("十六进制字符数必须为偶数，当前为 " + hex.length());
        }
        if (!hex.matches("[0-9A-F]+")) {
            throw new IllegalArgumentException("包含非法十六进制字符: " + hex);
        }
        return HexUtil.decodeHex(hex);
    }

    /** 以空格分组的大写十六进制串 */
    public static String format(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", bytes[i] & 0xff));
        }
        return sb.toString();
    }

    public static String formatCompact(byte[] bytes) {
        return HexUtil.encodeHexStr(bytes == null ? new byte[0] : bytes, false).toUpperCase();
    }

    /** 按 16 字节一行分组显示 */
    public static String formatWrapped(byte[] bytes, int bytesPerLine) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0 && i % bytesPerLine == 0) {
                sb.append('\n');
            } else if (i > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", bytes[i] & 0xff));
        }
        return sb.toString();
    }
}
