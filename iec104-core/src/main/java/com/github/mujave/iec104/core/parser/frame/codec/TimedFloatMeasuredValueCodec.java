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
import java.util.Collections;
import java.util.List;

public class TimedFloatMeasuredValueCodec extends AbstractInfoElementCodec {

    @Override
    public List<Ti> getSupportedTis() {
        return Collections.singletonList(Ti.M_ME_TF_1);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame) throws ParserException {
        return decode(msg, frame, Iec104ProtocolConfig.DEFAULT);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        List<InfoElement> elements = new ArrayList<>();
        boolean sq = frame.isSq();
        short number = frame.getNumber();
        int infoStart = config.getInfoStart();
        int ioaLen = config.getIoaFieldLength();
        int valueStart = config.getValueStart();
        int elemSize = 12; // 4 字节浮点 + 1 字节 QDS + 7 字节 CP56Time2a

        if (sq) {
            int requiredLen = valueStart + number * elemSize;
            assertLength(msg, requiredLen, "M_ME_TF_1(SQ=true)长度不足,需要" + requiredLen + "字节,实际" + msg.length + "字节");
            int sAddress = parseAddress(msg, infoStart, ioaLen);
            for (int i = 0; i < number; i++) {
                int elementStart = valueStart + i * elemSize;
                elements.add(InfoElement.<Float>builder()
                    .address(sAddress + i)
                    .value(parseFloat(msg, elementStart))
                    .qds((short) (msg[elementStart + 4] & 0xff))
                    .date(Cp56Time2a.of(ArrayUtil.sub(msg, elementStart + 5, elementStart + 12)))
                    .build());
            }
        } else {
            int requiredLen = infoStart + number * (ioaLen + elemSize);
            assertLength(msg, requiredLen, "M_ME_TF_1(SQ=false)长度不足,需要" + requiredLen + "字节,实际" + msg.length + "字节");
            for (int i = 0; i < number; i++) {
                int objectStart = infoStart + i * (ioaLen + elemSize);
                int elementStart = objectStart + ioaLen;
                elements.add(InfoElement.<Float>builder()
                    .address(parseAddress(msg, objectStart, ioaLen))
                    .value(parseFloat(msg, elementStart))
                    .qds((short) (msg[elementStart + 4] & 0xff))
                    .date(Cp56Time2a.of(ArrayUtil.sub(msg, elementStart + 5, elementStart + 12)))
                    .build());
            }
        }
        return elements;
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            byte[] val = writeFloat(element.getValue());
            out.write(val, 0, val.length);
            Short qds = element.getQds();
            out.write(qds == null ? 0 : qds & 0xff);
            byte[] time = writeTime2a(element);
            out.write(time, 0, time.length);
        }
        return out.toByteArray();
    }
}
