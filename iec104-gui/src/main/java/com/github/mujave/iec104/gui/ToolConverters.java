package com.github.mujave.iec104.gui;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.util.ByteUtil;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.core.parser.frame.Cp56Time2a;

import java.util.Date;

/**
 * GUI 工具箱背后的纯计算逻辑（可脱离 Swing 单元测试）。
 */
public final class ToolConverters {

    private ToolConverters() {
    }

    /** 按指定字段长度配置解析单条 APDU 报文 */
    public static AIec104Frame parseFrame(String hex, Iec104ProtocolConfig config) throws Exception {
        byte[] bytes = HexUtils.decode(hex);
        return new APDUParser(config).analysis(bytes);
    }

    /** 日期时间 -> CP56Time2a 7 字节十六进制 */
    public static String dateToTime2aHex(Date date) {
        return Cp56Time2a.of(date).toHexStr().toUpperCase();
    }

    /** CP56Time2a 7 字节十六进制 -> 格式化日期时间 */
    public static String time2aHexToDate(String hex) {
        byte[] bytes = HexUtils.decode(hex);
        if (bytes.length != 7) {
            throw new IllegalArgumentException("CP56Time2a 必须为 7 字节，当前为 " + bytes.length + " 字节");
        }
        Cp56Time2a time = Cp56Time2a.of(bytes);
        return time.toString(DatePattern.NORM_DATETIME_MS_PATTERN);
    }

    /** IEEE754 短浮点数 -> 4 字节小端十六进制 */
    public static String floatToHex(float value) {
        int bits = Float.floatToIntBits(value);
        return HexUtils.format(new byte[]{
                (byte) (bits & 0xff),
                (byte) ((bits >> 8) & 0xff),
                (byte) ((bits >> 16) & 0xff),
                (byte) ((bits >> 24) & 0xff)
        });
    }

    /** 4 字节小端十六进制 -> IEEE754 短浮点数 */
    public static float hexToFloat(String hex) {
        byte[] bytes = HexUtils.decode(hex);
        if (bytes.length != 4) {
            throw new IllegalArgumentException("短浮点数必须为 4 字节，当前为 " + bytes.length + " 字节");
        }
        return Float.intBitsToFloat(ByteUtil.bytesToInt(bytes));
    }

    public static final class RadixResult {
        public final int signed;
        public final long unsigned;
        public final String decimal;
        public final String unsignedDecimal;
        public final String hex;
        public final String binary;
        public final String octal;
        public final String byteBitView;

        RadixResult(int value) {
            this.signed = value;
            this.unsigned = value & 0xFFFFFFFFL;
            this.decimal = String.valueOf(value);
            this.unsignedDecimal = String.valueOf(this.unsigned);
            this.hex = "0x" + String.format("%08X", this.unsigned);
            String bits = Long.toBinaryString(this.unsigned);
            while (bits.length() < 32) {
                bits = "0" + bits;
            }
            this.binary = bits.substring(0, 8) + " " + bits.substring(8, 16) + " "
                    + bits.substring(16, 24) + " " + bits.substring(24, 32);
            this.byteBitView = "字节3  " + bits.substring(0, 8) + "\n"
                    + "字节2  " + bits.substring(8, 16) + "\n"
                    + "字节1  " + bits.substring(16, 24) + "\n"
                    + "字节0  " + bits.substring(24, 32);
            this.octal = Long.toOctalString(this.unsigned);
        }
    }

    /** 将 2/8/10/16 进制输入统一解析为 32 位整数视图 */
    public static RadixResult convertRadix(String input, int fromRadix) {
        String raw = input == null ? "" : input.trim();
        boolean negative = fromRadix == 10 && raw.startsWith("-");
        String text = HexUtils.normalize(raw);
        if (negative) {
            text = "-" + text;
        }
        if (text.isEmpty() || "-".equals(text)) {
            throw new IllegalArgumentException("请输入数值");
        }
        if (negative) {
            return new RadixResult((int) Long.parseLong(text, 10));
        }
        if (text.length() > 32) {
            throw new IllegalArgumentException("输入超出 32 位范围");
        }
        return new RadixResult((int) Long.parseLong(text, fromRadix));
    }

    /** 32 位整数运算 */
    public static int calculate(int a, int b, String op) {
        switch (op) {
            case "+": return a + b;
            case "-": return a - b;
            case "*": return a * b;
            case "/":
                if (b == 0) {
                    throw new IllegalArgumentException("除数不能为 0");
                }
                return a / b;
            case "&": return a & b;
            case "|": return a | b;
            case "^": return a ^ b;
            case "<<": return a << (b & 0x1f);
            case ">>": return a >> (b & 0x1f);
            default: throw new IllegalArgumentException("未知运算符: " + op);
        }
    }
}
