package com.github.mujave.iec104.core.parser.frame.codec;

import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AbstractInfoElementCodec;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CallResetInitCodec extends AbstractInfoElementCodec {

    private static final List<Ti> SUPPORTED_TIS = Arrays.asList(Ti.C_IC_NA_1, Ti.C_RP_NA_1, Ti.M_EI_NA_1);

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
        int infoStart = config.getInfoStart();
        int valueStart = config.getValueStart();
        int requiredLen = valueStart + 1;
        assertLength(msg, requiredLen, "召唤/复位/初始化结束命令长度不足,需要" + requiredLen + "字节");
        return Collections.singletonList(
            InfoElement.builder()
                .address(parseAddress(msg, infoStart, config.getIoaFieldLength()))
                .qds((short) (msg[valueStart] & 0xff))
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
            Short qds = element.getQds();
            out.write(qds == null ? 0 : qds & 0xff);
        }
        return out.toByteArray();
    }
}
