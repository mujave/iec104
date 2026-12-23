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
import java.util.Collections;
import java.util.List;

public class ClockSyncCodec extends AbstractInfoElementCodec {

    @Override
    public List<Ti> getSupportedTis() {
        return Collections.singletonList(Ti.C_CS_NA_1);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame) throws ParserException {
        return decode(msg, frame, Iec104ProtocolConfig.DEFAULT);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        int infoStart = config.getInfoStart();
        int valueStart = config.getValueStart();
        int requiredLen = valueStart + 7;
        assertLength(msg, requiredLen, "时钟同步命令长度不足,需要" + requiredLen + "字节");
        return Collections.singletonList(
            InfoElement.builder()
                .address(parseAddress(msg, infoStart, config.getIoaFieldLength()))
                .date(Cp56Time2a.of(ArrayUtil.sub(msg, valueStart, valueStart + 7)))
                .build()
        );
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            byte[] time = writeTime2a(element);
            out.write(time, 0, time.length);
        }
        return out.toByteArray();
    }
}
