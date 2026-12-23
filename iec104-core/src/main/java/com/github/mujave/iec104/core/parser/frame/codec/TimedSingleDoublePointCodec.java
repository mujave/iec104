package com.github.mujave.iec104.core.parser.frame.codec;

import cn.hutool.core.util.ArrayUtil;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AbstractInfoElementCodec;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.Cp56Time2a;
import com.github.mujave.iec104.core.parser.frame.InfoElement;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class TimedSingleDoublePointCodec extends AbstractInfoElementCodec {

    private static final List<Ti> SUPPORTED_TIS = Arrays.asList(Ti.M_SP_TB_1, Ti.M_DP_TB_1);

    @Override
    public List<Ti> getSupportedTis() {
        return SUPPORTED_TIS;
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame) throws ParserException {
        return decode(msg, frame, Iec104ProtocolConfig.DEFAULT);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        if (frame.isSq()) {
            throw new ParserException("带时标的单/双点遥信不支持SQ=1（地址连续）");
        }

        List<InfoElement> elements = new ArrayList<>();
        short number = frame.getNumber();
        int infoStart = config.getInfoStart();
        int ioaLen = config.getIoaFieldLength();
        int elemSize = 8; // 1 字节状态 + 7 字节 CP56Time2a
        int requiredLen = infoStart + number * (ioaLen + elemSize);
        assertLength(msg, requiredLen, "M_SP_TB_1/M_DP_TB_1长度不足,需要" + requiredLen + "字节,实际" + msg.length + "字节");

        for (int i = 0; i < number; i++) {
            int objectStart = infoStart + i * (ioaLen + elemSize);
            int valueStart = objectStart + ioaLen;
            elements.add(InfoElement.<Short>builder()
                .address(parseAddress(msg, objectStart, ioaLen))
                .value((short) (msg[valueStart] & 0xff))
                .date(Cp56Time2a.of(ArrayUtil.sub(msg, valueStart + 1, valueStart + 8)))
                .build());
        }
        return elements;
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (frame.isSq()) {
            throw new ParserException("带时标的单/双点遥信不支持SQ=1（地址连续）");
        }
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            out.write(intValue(element.getValue()) & 0xff);
            byte[] time = writeTime2a(element);
            out.write(time, 0, time.length);
        }
        return out.toByteArray();
    }
}
