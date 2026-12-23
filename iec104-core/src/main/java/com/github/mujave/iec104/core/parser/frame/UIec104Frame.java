package com.github.mujave.iec104.core.parser.frame;

import cn.hutool.core.util.StrUtil;
import com.github.mujave.iec104.core.constant.FrameType;
import com.github.mujave.iec104.core.constant.UFrameControlType;

/**
 * U格式 帧
 *
 * @author 张雨
 * @date 2023/11/23 9:31
 */
public class UIec104Frame extends AIec104Frame {

    private UFrameControlType function;

    public UIec104Frame() {
        this.setFrameType(FrameType.U);
    }

    public UFrameControlType getFunction() {
        return function;
    }

    public void setFunction(UFrameControlType function) {
        this.function = function;
    }

    @Override
    public String console() {
        return StrUtil.format("U帧 功能:{}", function.toString());
    }

    @Override
    public byte[] encode() {
        byte[] bytes = new byte[]{0x68, 0x04, 0x00, 0x00, 0x00, 0x00};
        switch (function) {
            case TESTFR_C:
                bytes[2] = (byte) 0b01000011;
                break;
            case STOPDT_C:
                bytes[2] = (byte) 0b00010011;
                break;
            case STARTDT_C:
                bytes[2] = (byte) 0b00000111;
                break;
            case TESTFR_V:
                bytes[2] = (byte) 0b10000011;
                break;
            case STOPDT_V:
                bytes[2] = (byte) 0b00100011;
                break;
            case STARTDT_V:
                bytes[2] = (byte) 0b00001011;
                break;  
        }
        return bytes;
    }

}
