package com.github.mujave.iec104.core.parser.frame;

import cn.hutool.core.util.ByteUtil;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.ParserException;

import java.io.ByteArrayOutputStream;
import java.util.List;

public abstract class AbstractInfoElementCodec implements InfoElementCodec {

    protected void assertLength(byte[] msg, int minLength, String errorMsg) throws ParserException {
        if (msg.length < minLength) {
            throw new ParserException(errorMsg);
        }
    }

    /** 默认 3 字节小端信息对象地址 */
    protected int parseAddress(byte[] msg, int offset) {
        return parseAddress(msg, offset, 3);
    }

    /** 可配置长度（1..4）的小端信息对象地址 */
    protected int parseAddress(byte[] msg, int offset, int length) {
        int value = 0;
        for (int i = 0; i < length; i++) {
            value |= (msg[offset + i] & 0xff) << (8 * i);
        }
        return value;
    }

    /** 2 字节小端有符号整数 */
    protected short parseShort(byte[] msg, int offset) {
        return ByteUtil.bytesToShort(new byte[]{msg[offset], msg[offset + 1]});
    }

    /** 4 字节小端 IEEE754 单精度浮点数 */
    protected float parseFloat(byte[] msg, int offset) {
        return Float.intBitsToFloat(ByteUtil.bytesToInt(
                new byte[]{msg[offset], msg[offset + 1], msg[offset + 2], msg[offset + 3]}));
    }

    /** 3 字节小端信息对象地址 */
    protected byte[] writeAddress(int address) {
        return writeAddress(address, 3);
    }

    /** 可配置长度（1..4）的小端信息对象地址 */
    protected byte[] writeAddress(int address, int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) ((address >> (8 * i)) & 0xff);
        }
        return bytes;
    }

    /** 2 字节小端整数 */
    protected byte[] writeShort(int value) {
        return new byte[]{
            (byte) (value & 0xff),
            (byte) ((value >> 8) & 0xff)
        };
    }

    /** 4 字节小端整数 */
    protected byte[] writeInt(int value) {
        return new byte[]{
            (byte) (value & 0xff),
            (byte) ((value >> 8) & 0xff),
            (byte) ((value >> 16) & 0xff),
            (byte) ((value >> 24) & 0xff)
        };
    }

    /** 4 字节小端 IEEE754 单精度浮点数 */
    protected byte[] writeFloat(Object value) throws ParserException {
        float f = ((Number) requireValue(value)).floatValue();
        return writeInt(Float.floatToIntBits(f));
    }

    protected int intValue(Object value) throws ParserException {
        return ((Number) requireValue(value)).intValue();
    }

    protected Object requireValue(Object value) throws ParserException {
        if (value == null) {
            throw new ParserException("信息元素值不能为空");
        }
        return value;
    }

    /** CP56Time2a 7 字节时标 */
    protected byte[] writeTime2a(InfoElement element) throws ParserException {
        if (element.getDate() == null) {
            throw new ParserException("信息元素时标不能为空");
        }
        return Cp56Time2a.of(element.getDate()).encode();
    }

    protected byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    @Override
    public Ti getTi() {
        List<Ti> supportedTis = getSupportedTis();
        return supportedTis.isEmpty() ? null : supportedTis.get(0);
    }
}
