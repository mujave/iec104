import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.constant.UFrameControlType;
import com.github.mujave.iec104.core.link.Iec104LinkConfig;
import com.github.mujave.iec104.core.link.Iec104LinkHandler;
import com.github.mujave.iec104.core.link.LinkEventListener;
import com.github.mujave.iec104.core.link.LinkRole;
import com.github.mujave.iec104.core.link.LinkState;
import com.github.mujave.iec104.core.net.ChannelAttributeKey;
import com.github.mujave.iec104.core.net.Iec104NettyChannelInitializer;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.core.parser.frame.IIec104Frame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;
import com.github.mujave.iec104.core.parser.frame.SIec104Frame;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.junit.Test;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/**
 * IEC 104 链路状态机集成测试：握手、序号窗口、S/U 帧、定时器、断链与环回联调。
 */
public class LinkStateMachineTest {

    private static class RecordingListener implements LinkEventListener {
        final List<AIec104Frame> frames = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        final List<LinkState> states = new ArrayList<>();
        volatile boolean closed;
        final CountDownLatch frameLatch = new CountDownLatch(1);
        final CountDownLatch activeLatch = new CountDownLatch(1);
        final CountDownLatch stoppedLatch = new CountDownLatch(1);
        final CountDownLatch closedLatch = new CountDownLatch(1);
        final CountDownLatch errorLatch = new CountDownLatch(1);

        @Override
        public void onFrame(AIec104Frame frame) {
            frames.add(frame);
            frameLatch.countDown();
        }

        @Override
        public void onStateChanged(LinkState oldState, LinkState newState) {
            states.add(newState);
            if (newState == LinkState.ACTIVE) {
                activeLatch.countDown();
            } else if (newState == LinkState.STOPPED) {
                stoppedLatch.countDown();
            }
        }

        @Override
        public void onError(String message, Throwable cause) {
            errors.add(message);
            errorLatch.countDown();
        }

        @Override
        public void onClosed() {
            closed = true;
            closedLatch.countDown();
        }

        String lastError() {
            return errors.isEmpty() ? "" : errors.get(errors.size() - 1);
        }
    }

    private static byte[] uFrameBytes(UFrameControlType function) {
        Iec104LinkHandler handler = new Iec104LinkHandler(LinkRole.CLIENT, new RecordingListener());
        return handler.uFrame(function).encode();
    }

    private static byte[] sFrameBytes(int receiveNo) {
        SIec104Frame frame = new SIec104Frame();
        frame.setReceiveNo((short) receiveNo);
        return frame.encode();
    }

    private static IIec104Frame iFrame(int sendNo, int receiveNo) {
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.M_SP_NA_1)
                .sq(false)
                .number((short) 1)
                .cot(Cot.PER_CYC)
                .address((short) 1)
                .infoElements(Collections.singletonList(
                        InfoElement.builder().address(100).value((short) 1).qds((short) 0).build()))
                .build();
        IIec104Frame frame = new IIec104Frame();
        frame.setSendNo((short) sendNo);
        frame.setReceiveNo((short) receiveNo);
        frame.setAsdu(asdu);
        return frame;
    }

    private static List<byte[]> drainOutbound(EmbeddedChannel channel) {
        List<byte[]> result = new ArrayList<>();
        Object msg;
        while ((msg = channel.readOutbound()) != null) {
            result.add((byte[]) msg);
        }
        return result;
    }

    private static boolean sameBytes(byte[] a, byte[] b) {
        if (a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    @Test
    public void testClientStartDtHandshake() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.CLIENT, listener));
        try {
            assertEquals(LinkState.WAIT_STARTDT_CON, listener.states.get(0));

            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STARTDT_C), outbound.get(0)));

            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_V));
            assertEquals(LinkState.ACTIVE, listener.states.get(listener.states.size() - 1));
            assertTrue(listener.errors.isEmpty());
        } finally {
            channel.finish();
        }
        assertTrue(listener.closed);
        assertEquals(LinkState.CLOSED, listener.states.get(listener.states.size() - 1));
    }

    @Test
    public void testServerStartDtAndWThresholdSFrame() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, listener));
        try {
            assertEquals(LinkState.WAIT_STARTDT_ACT, listener.states.get(listener.states.size() - 1));
            assertTrue(drainOutbound(channel).isEmpty());

            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            assertEquals(LinkState.ACTIVE, listener.states.get(listener.states.size() - 1));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STARTDT_V), outbound.get(0)));

            // w=8：前 7 帧不触发 S 帧，第 8 帧立即回 S 帧确认 8
            for (int i = 0; i < 8; i++) {
                channel.writeInbound(iFrame(i, 0).encode());
            }
            assertEquals(8, listener.frames.size());
            outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(sFrameBytes(8), outbound.get(0)));
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testSequenceMismatchClosesLink() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, listener));
        try {
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);
            channel.writeInbound(iFrame(1, 0).encode()); // 期望 sendNo=0
            assertTrue(listener.errorLatch.await(2, TimeUnit.SECONDS));
            assertTrue(listener.lastError().contains("序号错乱"));
            assertFalse(channel.isActive());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testSendWindowBackpressureAndAck() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(3, 2, 1000, 200, 2000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.CLIENT, config, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_V));
            drainOutbound(channel);

            for (int i = 0; i < 3; i++) {
                assertTrue(handler.send(iFrame(0, 0)));
            }
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(3, outbound.size());
            for (int i = 0; i < 3; i++) {
                IIec104Frame sent = (IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                        .analysis(outbound.get(i));
                assertEquals(i, sent.getSendNo());
                assertEquals(0, sent.getReceiveNo());
            }
            assertEquals(3, handler.getVS());

            // 第 4 帧窗口已满：进入发送队列，不丢帧也不占序号
            assertTrue(handler.send(iFrame(0, 0)));
            assertEquals(1, handler.getPendingFrameCount());
            assertEquals(3, handler.getVS());
            assertTrue(drainOutbound(channel).isEmpty());

            // 对端确认到 1，队列自动续发，取下一个序号 3
            channel.writeInbound(sFrameBytes(1));
            assertEquals(1, handler.getVA());
            assertEquals(0, handler.getPendingFrameCount());
            outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            IIec104Frame sent = (IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(0));
            assertEquals(3, sent.getSendNo());

            channel.writeInbound(sFrameBytes(99));
            assertTrue(listener.lastError().contains("确认越界"));
            assertFalse(channel.isActive());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testSendWindowQueuesInsteadOfDropping() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(3, 2, 2000, 200, 4000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, config, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            for (int i = 0; i < 3; i++) {
                assertTrue(handler.send(iFrame(0, 0)));
            }
            assertEquals(3, handler.getVS());
            assertEquals(3, drainOutbound(channel).size());

            // 第 4 帧窗口已满：进入发送队列，不丢帧、不占序号、不报错
            assertTrue(handler.send(iFrame(0, 0)));
            assertEquals(1, handler.getPendingFrameCount());
            assertEquals(3, handler.getVS());
            assertTrue(drainOutbound(channel).isEmpty());
            assertTrue(listener.errors.toString(), listener.errors.isEmpty());

            // 对端 S 帧确认到 1，V(A) 前移后队列自动续发一帧，序号为 3
            channel.writeInbound(sFrameBytes(1));
            assertEquals(1, handler.getVA());
            assertEquals(0, handler.getPendingFrameCount());
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            IIec104Frame sent = (IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(0));
            assertEquals(3, sent.getSendNo());
            assertEquals(4, handler.getVS());

            channel.writeInbound(sFrameBytes(99));
            assertTrue(listener.lastError().contains("确认越界"));
            assertFalse(channel.isActive());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testBurstSendingQueuesWithoutLoss() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(4, 2, 2000, 200, 4000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, config, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            final int total = 100;
            for (int i = 0; i < total; i++) {
                assertTrue("第 " + i + " 帧应被受理(发出或入队)", handler.send(iFrame(0, 0)));
            }
            assertEquals(total - 4, handler.getPendingFrameCount());
            assertEquals(4, handler.getVS());

            List<Integer> sentSeq = new ArrayList<>();
            int guard = 0;
            while (sentSeq.size() < total && guard++ < 100) {
                for (byte[] out : drainOutbound(channel)) {
                    IIec104Frame frame = (IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                            .analysis(out);
                    sentSeq.add((int) frame.getSendNo());
                }
                if (sentSeq.size() >= total) {
                    break;
                }
                channel.writeInbound(sFrameBytes(handler.getVS()));
            }

            assertEquals(total, sentSeq.size());
            for (int i = 0; i < total; i++) {
                assertEquals(i, sentSeq.get(i).intValue());
            }
            assertEquals(0, handler.getPendingFrameCount());
            assertEquals(total, handler.getVS());
            assertTrue("突发发送不应产生错误: " + listener.errors, listener.errors.isEmpty());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testSendQueueOverflowRejectsNewFrame() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(2, 2, 2000, 200, 4000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(
                new Iec104LinkHandler(LinkRole.SERVER, config, listener, Iec104ProtocolConfig.DEFAULT, 3));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            for (int i = 0; i < 2; i++) {
                assertTrue(handler.send(iFrame(0, 0)));
            }
            assertEquals(2, drainOutbound(channel).size());
            for (int i = 0; i < 3; i++) {
                assertTrue(handler.send(iFrame(0, 0)));
            }
            assertEquals(3, handler.getPendingFrameCount());

            assertFalse(handler.send(iFrame(0, 0)));
            assertTrue(listener.lastError().contains("发送队列已满"));
            assertEquals(3, handler.getPendingFrameCount());
            assertEquals(2, handler.getVS());

            // 确认到达后先发 2 帧（序号 2、3），再确认后发最后 1 帧（序号 4）
            channel.writeInbound(sFrameBytes(2));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(2, outbound.size());
            assertEquals(2, ((IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(0))).getSendNo());
            assertEquals(3, ((IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(1))).getSendNo());
            assertEquals(1, handler.getPendingFrameCount());

            channel.writeInbound(sFrameBytes(4));
            outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertEquals(4, ((IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(0))).getSendNo());
            assertEquals(0, handler.getPendingFrameCount());
            assertEquals(5, handler.getVS());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testQueuedFramesResumeAfterReStartDt() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(2, 2, 2000, 200, 4000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, config, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            for (int i = 0; i < 4; i++) {
                assertTrue(handler.send(iFrame(0, 0)));
            }
            assertEquals(2, handler.getVS());
            assertEquals(2, handler.getPendingFrameCount());
            assertEquals(2, drainOutbound(channel).size());

            // 对端发起 STOPDT：确认已发 2 帧后进入 STOPPED，队列保留
            channel.writeInbound(uFrameBytes(UFrameControlType.STOPDT_C));
            assertEquals(LinkState.STOPDT_PENDING, listener.states.get(listener.states.size() - 1));
            assertEquals(2, handler.getPendingFrameCount());

            channel.writeInbound(sFrameBytes(2));
            assertEquals(LinkState.STOPPED, listener.states.get(listener.states.size() - 1));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STOPDT_V), outbound.get(0)));
            assertEquals(2, handler.getPendingFrameCount());

            // 对端重新 STARTDT：回到 ACTIVE 后自动续发排队帧（序号 2、3）
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            assertEquals(LinkState.ACTIVE, listener.states.get(listener.states.size() - 1));
            outbound = drainOutbound(channel);
            assertEquals(3, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STARTDT_V), outbound.get(0)));
            assertEquals(2, ((IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(1))).getSendNo());
            assertEquals(3, ((IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(2))).getSendNo());
            assertEquals(0, handler.getPendingFrameCount());
            assertEquals(4, handler.getVS());
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testCloseReportsDroppedQueuedFrames() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(2, 2, 2000, 200, 4000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, config, listener));
        Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
        channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
        drainOutbound(channel);

        for (int i = 0; i < 3; i++) {
            assertTrue(handler.send(iFrame(0, 0)));
        }
        assertEquals(1, handler.getPendingFrameCount());

        channel.finish();
        assertEquals(0, handler.getPendingFrameCount());
        assertTrue(listener.lastError().contains("1 帧未发出已丢弃"));
    }

    @Test
    public void testTestFrameAndStopDtWithoutOutstanding() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, listener));
        try {
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            channel.writeInbound(uFrameBytes(UFrameControlType.TESTFR_C));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.TESTFR_V), outbound.get(0)));

            channel.writeInbound(uFrameBytes(UFrameControlType.STOPDT_C));
            outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STOPDT_V), outbound.get(0)));
            assertEquals(LinkState.STOPPED, listener.states.get(listener.states.size() - 1));

            channel.writeInbound(iFrame(0, 0).encode());
            assertTrue(listener.lastError().contains("非数据传输状态"));
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testStopDtWaitsForOutstandingIFrames() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            assertTrue(handler.send(iFrame(0, 0)));
            drainOutbound(channel);
            assertEquals(1, handler.getVS());
            assertEquals(0, handler.getVA());

            channel.writeInbound(uFrameBytes(UFrameControlType.STOPDT_C));
            assertEquals(LinkState.STOPDT_PENDING, listener.states.get(listener.states.size() - 1));
            assertTrue(drainOutbound(channel).isEmpty());

            channel.writeInbound(sFrameBytes(1));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            assertTrue(sameBytes(uFrameBytes(UFrameControlType.STOPDT_V), outbound.get(0)));
            assertEquals(LinkState.STOPPED, listener.states.get(listener.states.size() - 1));
        } finally {
            channel.finish();
        }
    }

    @Test
    public void testT2SFrameAndT3AndT1Timeout() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(4, 4, 600, 120, 1000);
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, config, listener));
        // EmbeddedEventLoop 不会自动推进定时任务，需由测试线程驱动 runPendingTasks
        Thread timerPump = new Thread(() -> {
            while (channel.isActive()) {
                channel.runPendingTasks();
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
        timerPump.setDaemon(true);
        timerPump.start();
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);
            channel.writeInbound(iFrame(0, 0).encode());
            drainOutbound(channel);

            // t2=120ms 后补发 S 帧
            long deadline = System.currentTimeMillis() + 1000;
            boolean gotS = false;
            while (System.currentTimeMillis() < deadline && !gotS) {
                for (byte[] out : drainOutbound(channel)) {
                    if (out.length == 6 && (out[2] & 0x03) == 0x01) {
                        assertTrue(sameBytes(sFrameBytes(1), out));
                        gotS = true;
                    }
                }
                if (!gotS) {
                    Thread.sleep(20);
                }
            }
            assertTrue("t2 应触发 S 帧", gotS);

            // t3=1000ms 后发 TESTFR_C（定时器在 t2 补发 S 帧时重启）
            deadline = System.currentTimeMillis() + 2000;
            boolean gotTest = false;
            while (System.currentTimeMillis() < deadline && !gotTest) {
                for (byte[] out : drainOutbound(channel)) {
                    if (sameBytes(uFrameBytes(UFrameControlType.TESTFR_C), out)) {
                        gotTest = true;
                    }
                }
                if (!gotTest) {
                    Thread.sleep(20);
                }
            }
            assertTrue("t3 应触发 TESTFR_C", gotTest);
            channel.writeInbound(uFrameBytes(UFrameControlType.TESTFR_V));

            // 本端发送 I 帧但始终不收确认，t1=600ms 后断链
            assertTrue(handler.send(iFrame(0, 0)));
            drainOutbound(channel);
            assertTrue("t1 超时应关闭链路", listener.errorLatch.await(2, TimeUnit.SECONDS));
            assertTrue(listener.lastError().contains("t1 超时"));
        } finally {
            timerPump.interrupt();
            try {
                timerPump.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            channel.finish();
        }
    }

    @Test
    public void testSequenceWrapAround() throws Exception {
        RecordingListener listener = new RecordingListener();
        EmbeddedChannel channel = new EmbeddedChannel(new Iec104LinkHandler(LinkRole.SERVER, listener));
        try {
            Iec104LinkHandler handler = (Iec104LinkHandler) channel.pipeline().get(Iec104LinkHandler.class);
            channel.writeInbound(uFrameBytes(UFrameControlType.STARTDT_C));
            drainOutbound(channel);

            setField(handler, "vS", 32767);
            setField(handler, "vA", 32767);
            setField(handler, "vR", 32767);
            setField(handler, "ackR", 32767);

            assertTrue(handler.send(iFrame(0, 0)));
            List<byte[]> outbound = drainOutbound(channel);
            assertEquals(1, outbound.size());
            IIec104Frame sent = (IIec104Frame) new com.github.mujave.iec104.core.parser.APDUParser()
                    .analysis(outbound.get(0));
            assertEquals(32767, sent.getSendNo());
            assertEquals(32767, sent.getReceiveNo());
            assertEquals(0, handler.getVS());

            // 对端发来 sendNo=32767, receiveNo=0 的帧，应通过校验且 vR 回绕为 0
            channel.writeInbound(iFrame(32767, 0).encode());
            assertEquals(1, listener.frames.size());
            assertEquals(0, handler.getVR());
            assertEquals(0, handler.getVA());
            assertEquals(0, handler.getVS());
            assertTrue(listener.errors.isEmpty());
        } finally {
            channel.finish();
        }
    }

    private static void setField(Object target, String name, int value) throws Exception {
        Field field = Iec104LinkHandler.class.getDeclaredField(name);
        field.setAccessible(true);
        field.setInt(target, value);
    }

    @Test
    public void testSeqDiffModulo() throws Exception {
        assertEquals(1, Iec104LinkHandler.seqDiff(0, 32767));
        assertEquals(32767, Iec104LinkHandler.seqDiff(32767, 0));
        assertEquals(12, Iec104LinkHandler.seqDiff(12, 0));
        assertEquals(0, Iec104LinkHandler.seqDiff(5, 5));
    }

    @Test
    public void testRealTcpLoopbackClientServer() throws Exception {
        Iec104LinkConfig config = new Iec104LinkConfig(12, 8, 2000, 200, 5000);
        final RecordingListener serverListener = new RecordingListener();
        final RecordingListener clientListener = new RecordingListener();
        final AtomicReference<Iec104LinkHandler> serverHandlerRef = new AtomicReference<>();

        NioEventLoopGroup boss = new NioEventLoopGroup(1);
        NioEventLoopGroup worker = new NioEventLoopGroup(2);
        Channel serverChannel = null;
        Channel clientChannel = null;
        try {
            ServerBootstrap sb = new ServerBootstrap();
            sb.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new Iec104NettyChannelInitializer(LinkRole.SERVER, config, serverListener) {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            super.initChannel(ch);
                            serverHandlerRef.set(ch.attr(ChannelAttributeKey.LINK_HANDLER_KEY).get());
                        }
                    });
            serverChannel = sb.bind(0).sync().channel();
            int port = ((InetSocketAddress) serverChannel.localAddress()).getPort();

            Bootstrap cb = new Bootstrap();
            cb.group(worker)
                    .channel(NioSocketChannel.class)
                    .handler(new Iec104NettyChannelInitializer(LinkRole.CLIENT, config, clientListener));
            clientChannel = cb.connect("127.0.0.1", port).sync().channel();

            assertTrue("客户端应进入 ACTIVE", clientListener.activeLatch.await(3, TimeUnit.SECONDS));
            assertTrue("服务端应进入 ACTIVE", serverListener.activeLatch.await(3, TimeUnit.SECONDS));

            Iec104LinkHandler clientHandler = clientChannel.attr(ChannelAttributeKey.LINK_HANDLER_KEY).get();
            Iec104LinkHandler serverHandler = serverHandlerRef.get();
            assertNotNull(clientHandler);
            assertNotNull(serverHandler);

            // 客户端 -> 服务端 I 帧
            assertTrue(clientHandler.send(iFrame(0, 0)));
            assertTrue("服务端应收到 I 帧", serverListener.frameLatch.await(3, TimeUnit.SECONDS));
            assertEquals(1, clientHandler.getVS());
            assertEquals(0, ((IIec104Frame) serverListener.frames.get(0)).getSendNo());
            assertEquals(1, serverHandler.getVR());

            // 服务端 -> 客户端 I 帧（带对端确认号 vR=1）
            final CountDownLatch clientFrameLatch = clientListener.frameLatch;
            assertTrue(serverHandler.send(iFrame(0, 0)));
            assertTrue("客户端应收到 I 帧", clientFrameLatch.await(3, TimeUnit.SECONDS));
            assertEquals(1, clientHandler.getVR());
            assertEquals(1, serverHandler.getVS());
            // 客户端无后续 I 帧可捎带确认，等待 t2 触发 S 帧后服务端 V(A) 前进
            long ackDeadline = System.currentTimeMillis() + 2000;
            while (serverHandler.getVA() != 1 && System.currentTimeMillis() < ackDeadline) {
                Thread.sleep(20);
            }
            assertEquals(1, serverHandler.getVA());

            // 客户端发起 STOPDT，双方应都进入 STOPPED
            assertTrue(clientHandler.stopDataTransfer());
            assertTrue("客户端应 STOPPED", clientListener.stoppedLatch.await(3, TimeUnit.SECONDS));
            assertTrue("服务端应 STOPPED", serverListener.stoppedLatch.await(3, TimeUnit.SECONDS));

            assertTrue("链路应无错误", clientListener.errors.isEmpty());
            assertTrue("链路应无错误", serverListener.errors.isEmpty());
        } finally {
            if (clientChannel != null) {
                clientChannel.close().syncUninterruptibly();
            }
            if (serverChannel != null) {
                serverChannel.close().syncUninterruptibly();
            }
            worker.shutdownGracefully().syncUninterruptibly();
            boss.shutdownGracefully().syncUninterruptibly();
        }
    }
}
