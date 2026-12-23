import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.HexUtil;
import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.link.Iec104LinkHandler;
import com.github.mujave.iec104.core.link.LinkRole;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.frame.*;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.*;

/**
 * 可配置字段长度（CoT / CA / IOA）的解析与编码往返测试。
 */
public class ProtocolConfigTest {

    private static final Date FIXED_TIME = DateUtil.parse("2026-12-23 11:30:00.123", "yyyy-MM-dd HH:mm:ss.SSS");

    private static IIec104Frame buildFrame(Iec104ProtocolConfig cfg, Ti ti, boolean sq, Cot cot,
                                           int originator, int caAddr, Short qos, InfoElement<?>... elements) {
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(ti)
                .sq(sq)
                .number((short) elements.length)
                .cot(cot)
                .originatorAddress((short) originator)
                .address((short) caAddr)
                .qos(qos)
                .infoElements(new ArrayList<InfoElement>(Arrays.asList(elements)))
                .config(cfg)
                .build();
        IIec104Frame frame = new IIec104Frame();
        frame.setConfig(cfg);
        frame.setSendNo((short) 7);
        frame.setReceiveNo((short) 3);
        frame.setAsdu(asdu);
        return frame;
    }

    private static void assertRoundTrip(Iec104ProtocolConfig cfg, IIec104Frame frame) throws Exception {
        byte[] encoded = frame.encode();
        APDUParser parser = new APDUParser(cfg);
        AIec104Frame parsed = parser.analysis(encoded);
        assertTrue(parsed instanceof IIec104Frame);
        IIec104Frame iFrame = (IIec104Frame) parsed;
        assertEquals(7, iFrame.getSendNo());
        assertEquals(3, iFrame.getReceiveNo());
        assertEquals(frame.getAsdu().getTi(), iFrame.getAsdu().getTi());
        assertEquals(frame.getAsdu().getCot(), iFrame.getAsdu().getCot());
        assertEquals(frame.getAsdu().getAddress(), iFrame.getAsdu().getAddress());
        assertEquals(frame.getAsdu().getQos(), iFrame.getAsdu().getQos());
        assertArrayEquals(encoded, iFrame.encode());
    }

    @Test
    public void testConfigValidationAndOffsets() {
        Iec104ProtocolConfig def = Iec104ProtocolConfig.DEFAULT;
        assertEquals(12, def.getInfoStart());
        assertEquals(15, def.getValueStart());
        assertTrue(def.hasOriginatorAddress());

        Iec104ProtocolConfig compact = new Iec104ProtocolConfig(1, 1, 2);
        assertEquals(10, compact.getInfoStart());
        assertEquals(12, compact.getValueStart());
        assertFalse(compact.hasOriginatorAddress());

        try {
            new Iec104ProtocolConfig(3, 2, 3);
            fail("CoT 长度 3 应非法");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new Iec104ProtocolConfig(2, 0, 3);
            fail("CA 长度 0 应非法");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new Iec104ProtocolConfig(2, 2, 5);
            fail("IOA 长度 5 应非法");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void testAllFieldLengthCombinationsForMultiElement() throws Exception {
        int[] ioaLengths = {1, 2, 3, 4};
        for (int cotLen : new int[]{1, 2}) {
            for (int caLen : new int[]{1, 2}) {
                for (int ioaLen : ioaLengths) {
                    Iec104ProtocolConfig cfg = new Iec104ProtocolConfig(cotLen, caLen, ioaLen);
                    IIec104Frame frame = buildFrame(cfg, Ti.M_SP_NA_1, false, Cot.SPONT, 5, 0x1234, null,
                            InfoElement.builder().address(0x10203).value((short) 1).build(),
                            InfoElement.builder().address(0x10204).value((short) 0).build());
                    byte[] encoded = frame.encode();
                    // 校验长度：APCI 6 + TI 1 + VSQ 1 + CoT + CA + 2*(IOA + 1)
                    assertEquals(6 + 2 + cotLen + caLen + 2 * (ioaLen + 1), encoded.length);

                    IIec104Frame parsed = (IIec104Frame) new APDUParser(cfg).analysis(encoded);
                    assertEquals(cotLen == 2 ? 5 : 0, parsed.getAsdu().getOriginatorAddress());
                    assertEquals(caLen == 2 ? 0x1234 : 0x34, parsed.getAsdu().getAddress());
                    assertEquals(2, parsed.getAsdu().getInfoElements().size());
                    int expectedAddr = ioaLen >= 3 ? 0x10203 : ((0x10203) & ((1 << (8 * ioaLen)) - 1));
                    assertEquals(expectedAddr, parsed.getAsdu().getInfoElements().get(0).getAddress());
                    assertEquals((short) 1, parsed.getAsdu().getInfoElements().get(0).getValue());
                    assertArrayEquals(encoded, parsed.encode());
                }
            }
        }
    }

    @Test
    public void testAllTenCodecsWithCompactConfig() throws Exception {
        Iec104ProtocolConfig cfg = new Iec104ProtocolConfig(1, 1, 2);
        List<IIec104Frame> frames = new ArrayList<>();

        frames.add(buildFrame(cfg, Ti.C_IC_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).qds((short) 0x06).build()));
        frames.add(buildFrame(cfg, Ti.C_RP_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).qds((short) 0x01).build()));
        frames.add(buildFrame(cfg, Ti.M_EI_NA_1, false, Cot.START_ACT, 0, 1, null,
                InfoElement.builder().address(0x100).qds((short) 0x00).build()));
        frames.add(buildFrame(cfg, Ti.C_CS_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).date(FIXED_TIME).build()));
        frames.add(buildFrame(cfg, Ti.M_SP_NA_1, true, Cot.PER_CYC, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 1).build(),
                InfoElement.builder().address(0x101).value((short) 0).build()));
        frames.add(buildFrame(cfg, Ti.M_DP_NA_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 2).build()));
        frames.add(buildFrame(cfg, Ti.M_SP_TB_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 1).date(FIXED_TIME).build()));
        frames.add(buildFrame(cfg, Ti.M_DP_TB_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 2).date(FIXED_TIME).build()));
        frames.add(buildFrame(cfg, Ti.M_ME_NA_1, true, Cot.PER_CYC, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 1234).qds((short) 0).build(),
                InfoElement.builder().address(0x101).value((short) -567).qds((short) 0).build()));
        frames.add(buildFrame(cfg, Ti.M_ME_NB_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value((short) 2222).qds((short) 0).build()));
        frames.add(buildFrame(cfg, Ti.M_ME_NC_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value(3.25f).qds((short) 0).build()));
        frames.add(buildFrame(cfg, Ti.M_ME_TF_1, false, Cot.SPONT, 0, 1, null,
                InfoElement.builder().address(0x100).value(4.75f).qds((short) 0).date(FIXED_TIME).build()));
        frames.add(buildFrame(cfg, Ti.C_SC_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).value(new SinglePointRemoteControl(true, 1)).build()));
        frames.add(buildFrame(cfg, Ti.C_DC_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).value(new DoublePointRemoteControl(false, 2)).build()));
        frames.add(buildFrame(cfg, Ti.C_RC_NA_1, false, Cot.ACT, 0, 1, null,
                InfoElement.builder().address(0x100).value(new RemoteDebug(true, 1)).build()));
        frames.add(buildFrame(cfg, Ti.C_RD_NA_1, false, Cot.REQ, 0, 1, null,
                InfoElement.builder().address(0x100).value(1.5f).build()));
        frames.add(buildFrame(cfg, Ti.C_RD_NA_2, false, Cot.REQ, 0, 1, null,
                InfoElement.builder().address(0x100).value(1.5f).build(),
                InfoElement.builder().address(0x101).value(2.5f).build()));
        frames.add(buildFrame(cfg, Ti.C_SE_NB_1, false, Cot.ACT, 0, 1, (short) 0x80,
                InfoElement.builder().address(0x100).value((short) 100).build()));
        frames.add(buildFrame(cfg, Ti.C_SE_NC_1, false, Cot.ACT, 0, 1, (short) 0x80,
                InfoElement.builder().address(0x100).value(2.5f).build()));
        frames.add(buildFrame(cfg, Ti.C_SE_NA_2, false, Cot.ACT, 0, 1, (short) 0x80,
                InfoElement.builder().address(0x100).value(2.5f).build(),
                InfoElement.builder().address(0x101).value(3.5f).build()));

        for (IIec104Frame frame : frames) {
            assertRoundTrip(cfg, frame);
        }
        assertEquals(20, frames.size());
    }

    @Test
    public void testExplicitCompactWireBytes() throws Exception {
        // CoT=1, CA=1, IOA=2 的 M_SP_NA_1(SQ=false, 1 元素, IOA=0x0064, 值=1)
        // 68 0B 00 00 02 00 | 01 01 03 01 | 64 00 01
        Iec104ProtocolConfig cfg = new Iec104ProtocolConfig(1, 1, 2);
        byte[] wire = new byte[]{
                0x68, 0x0B, 0x00, 0x00, 0x02, 0x00,
                0x01, 0x01, 0x03, 0x01,
                0x64, 0x00, 0x01
        };
        IIec104Frame parsed = (IIec104Frame) new APDUParser(cfg).analysis(wire);
        assertEquals(Ti.M_SP_NA_1, parsed.getAsdu().getTi());
        assertEquals(Cot.SPONT, parsed.getAsdu().getCot());
        assertEquals(0, parsed.getAsdu().getOriginatorAddress());
        assertEquals(1, parsed.getAsdu().getAddress());
        assertEquals(100, parsed.getAsdu().getInfoElements().get(0).getAddress());
        assertEquals((short) 1, parsed.getAsdu().getInfoElements().get(0).getValue());
        assertArrayEquals(wire, parsed.encode());
    }

    @Test
    public void testLinkHandlerWithCustomProtocolConfig() {
        Iec104ProtocolConfig cfg = new Iec104ProtocolConfig(1, 1, 2);
        final List<AIec104Frame> received = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        Iec104LinkHandler handler = new Iec104LinkHandler(LinkRole.SERVER,
                new com.github.mujave.iec104.core.link.Iec104LinkConfig(),
                new com.github.mujave.iec104.core.link.LinkEventListener() {
                    @Override
                    public void onFrame(AIec104Frame frame) {
                        received.add(frame);
                    }

                    @Override
                    public void onError(String message, Throwable cause) {
                        errors.add(message);
                    }
                }, cfg);
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        try {
            channel.writeInbound(Iec104LinkHandler.uFrame(
                    com.github.mujave.iec104.core.constant.UFrameControlType.STARTDT_C).encode());
            while (channel.readOutbound() != null) {
            }

            IIec104Frame inbound = buildFrame(cfg, Ti.M_SP_NA_1, false, Cot.SPONT, 0, 9, null,
                    InfoElement.builder().address(0x200).value((short) 1).build());
            inbound.setSendNo((short) 0);
            inbound.setReceiveNo((short) 0);
            channel.writeInbound(inbound.encode());
            assertEquals(1, received.size());
            assertEquals(0x200, ((IIec104Frame) received.get(0)).getAsdu().getInfoElements().get(0).getAddress());
            assertEquals(9, ((IIec104Frame) received.get(0)).getAsdu().getAddress());
            assertTrue(errors.isEmpty());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testDefaultConfigStillMatchesLegacyWire() throws Exception {
        byte[] legacy = new byte[]{
                0x68, 0x0E, 0x00, 0x00, 0x02, 0x00,
                0x01, 0x01, 0x03, 0x00, 0x01, 0x00,
                0x64, 0x00, 0x00, 0x01
        };
        IIec104Frame parsed = (IIec104Frame) new APDUParser().analysis(legacy);
        assertEquals(Iec104ProtocolConfig.DEFAULT, parsed.getAsdu().getConfig());
        assertArrayEquals(legacy, parsed.encode());
    }
}
