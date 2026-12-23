package com.github.mujave.iec104.core.parser;

import cn.hutool.core.util.ByteUtil;
import com.github.mujave.iec104.core.constant.FrameType;
import com.github.mujave.iec104.core.constant.UFrameControlType;
import com.github.mujave.iec104.core.parser.frame.*;

/**
 * APCI (Application Protocol Control Information) 解析器
 *
 * <p>APCI 是 IEC 104 协议的控制信息部分，负责帧的传输控制。
 * 根据控制域的不同，APCI 分为三种帧类型：
 * <ul>
 *   <li><b>I帧 (Information Frame)</b>: 信息帧，用于传输用户数据</li>
 *   <li><b>S帧 (Supervisory Frame)</b>: 监控帧，用于确认接收</li>
 *   <li><b>U帧 (Unnumbered Frame)</b>: 无编号帧，用于控制功能</li>
 * </ul>
 *
 * @author 张雨
 * @date 2023/11/23 11:20
 */
class APCIParser implements Parser {

    /** ASDU 解析器实例 */
    ASDUParser asduParser;

    APCIParser() {
        this(Iec104ProtocolConfig.DEFAULT);
    }

    APCIParser(Iec104ProtocolConfig config) {
        this.asduParser = new ASDUParser(config);
    }

    public FrameType identifyFrameType(byte[] msg) {
        short b_1 = (short) (msg[2] & 0b11111111);
        short b_3 = (short) (msg[4] & 0b11111111);

        if ((b_1 & 0b00000001) == 0 && (b_3 & 0b00000001) == 0) {
            return FrameType.I;
        } else if ((b_1 & 0b00000011) == 1 && (b_3 & 0b00000001) == 0) {
            return FrameType.S;
        } else if ((b_1 & 0b00000011) == 3 && (b_3 & 0b00000001) == 0) {
            return FrameType.U;
        }
        return FrameType.UNKNOWN;
    }

    @Override
    public AIec104Frame analysis(byte[] msg) throws ParserException {
        FrameType frameType = identifyFrameType(msg);
        int declaredLen = msg[1] & 0xff;

        switch (frameType) {
            case I:
                int minAsduHeader = asduParser.getConfig().getInfoStart() - 6;
                if (declaredLen < 4 + minAsduHeader) {
                    throw new ParserException("I帧ASDU长度不足,至少需要" + (4 + minAsduHeader) + "字节");
                }
                return analysis_I(msg);
            case S:
                if (declaredLen != 4) {
                    throw new ParserException("S帧长度必须为4字节");
                }
                return analysis_S(msg);
            case U:
                if (declaredLen != 4) {
                    throw new ParserException("U帧长度必须为4字节");
                }
                return analysis_U(msg);
            default:
                return null;
        }
    }

    public IIec104Frame analysis_I(byte[] msg) throws ParserException {
        IIec104Frame frame = new IIec104Frame();

        // 先按无符号转成 16 位再去掉最低位，避免 15 位序号 >= 16384 时符号扩展
        frame.setSendNo((short) ((ByteUtil.bytesToShort(new byte[]{msg[2], msg[3]}) & 0xffff) >> 1));
        frame.setReceiveNo((short) ((ByteUtil.bytesToShort(new byte[]{msg[4], msg[5]}) & 0xffff) >> 1));

        try {
            ASDUFrame asdu = asduParser.analysis(msg);
            frame.setAsdu(asdu);
            frame.setConfig(asduParser.getConfig());
            return frame;
        } catch (Exception e) {
            throw new ParserException("解析I帧出现错误 (" + e.getMessage() + ")");
        }
    }

    public SIec104Frame analysis_S(byte[] msg) {
        short receiveNo = (short) ((ByteUtil.bytesToShort(new byte[]{msg[4], msg[5]}) & 0xffff) >> 1);
        SIec104Frame frame = new SIec104Frame();
        frame.setReceiveNo(receiveNo);
        return frame;
    }

    public UIec104Frame analysis_U(byte[] msg) {
        UIec104Frame uIec104Frame = new UIec104Frame();
        short b_1 = (short) ((msg[2] & 0xff) >> 2);

        switch (b_1) {
            case 1:
                uIec104Frame.setFunction(UFrameControlType.STARTDT_C);
                break;
            case 2:
                uIec104Frame.setFunction(UFrameControlType.STARTDT_V);
                break;
            case 4:
                uIec104Frame.setFunction(UFrameControlType.STOPDT_C);
                break;
            case 8:
                uIec104Frame.setFunction(UFrameControlType.STOPDT_V);
                break;
            case 16:
                uIec104Frame.setFunction(UFrameControlType.TESTFR_C);
                break;
            case 32:
                uIec104Frame.setFunction(UFrameControlType.TESTFR_V);
                break;
        }
        return uIec104Frame;
    }
}
