package com.github.mujave.iec104.core.link;

import com.github.mujave.iec104.core.constant.UFrameControlType;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.core.parser.frame.IIec104Frame;
import com.github.mujave.iec104.core.parser.frame.SIec104Frame;
import com.github.mujave.iec104.core.parser.frame.UIec104Frame;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * IEC 104 链路控制状态机（Netty 入站处理器）。
 * <p>
 * 原业务侧的 switch/case 只回答"这帧是什么"，本处理器回答"当前状态下这帧是否合法、
 * 序号如何递增、是否回 S/U 帧、定时器如何启停、何时断链"。业务侧只需实现
 * {@link LinkEventListener#onFrame(AIec104Frame)}，通过
 * {@link #send(AIec104Frame)} 发送 ASDU。
 * <p>
 * 发送窗口（k）满时，I 帧不会丢弃，而是进入发送队列 pendingFrames，
 * 待对端 S/I 帧确认推动 V(A) 前进后按 FIFO 自动续发；队列超过 {@link #maxQueuedFrames} 时才拒绝。
 * <p>
 * 所有状态与计数器仅在 Channel 的 EventLoop 线程内修改，不依赖 synchronized；
 * 外部线程调用 {@link #send(AIec104Frame)} 会自动投递到 EventLoop。
 */
public class Iec104LinkHandler extends SimpleChannelInboundHandler<byte[]> {

    private static final Logger log = LoggerFactory.getLogger(Iec104LinkHandler.class);

    /** 15 位序号模数 */
    public static final int MODULO = 1 << 15;

    /** 发送队列默认上限（帧数） */
    public static final int DEFAULT_MAX_QUEUED_FRAMES = 1024;

    private final APDUParser parser;
    private final LinkRole role;
    private final Iec104LinkConfig config;
    private final Iec104ProtocolConfig protocolConfig;
    private final LinkEventListener listener;
    /** 窗口满时暂存的待发 I 帧，仅在 EventLoop 线程内读写 */
    private final Deque<IIec104Frame> pendingFrames = new ArrayDeque<>();
    /** 发送队列上限，超过则拒绝新帧并回调错误 */
    private final int maxQueuedFrames;

    /** 当前链路状态 */
    private volatile LinkState state = LinkState.CLOSED;
    /** V(S)：下一个待发送 I 帧的发送序号 */
    private volatile int vS;
    /** V(R)：下一个期望收到的 I 帧发送序号 */
    private volatile int vR;
    /** V(A)：对端已确认的最大发送序号（下一个待确认序号） */
    private volatile int vA;
    /** 本端最近一次通过 S/I 帧向对端确认的接收序号 */
    private volatile int ackR;

    private ChannelHandlerContext ctx;
    private boolean closed;
    /** STOPDT_PENDING 下，STOPDT_C 是由本端发起还是对端发起 */
    private boolean stopDtInitiatedByUs;

    private ScheduledFuture<?> t1Future;
    private ScheduledFuture<?> t2Future;
    private ScheduledFuture<?> t3Future;
    private ScheduledFuture<?> t3AckFuture;

    public Iec104LinkHandler(LinkRole role, LinkEventListener listener) {
        this(role, new Iec104LinkConfig(), listener, Iec104ProtocolConfig.DEFAULT);
    }

    public Iec104LinkHandler(LinkRole role, Iec104LinkConfig config, LinkEventListener listener) {
        this(role, config, listener, Iec104ProtocolConfig.DEFAULT);
    }

    public Iec104LinkHandler(LinkRole role, Iec104LinkConfig config, LinkEventListener listener,
                             Iec104ProtocolConfig protocolConfig) {
        this(role, config, listener, protocolConfig, DEFAULT_MAX_QUEUED_FRAMES);
    }

    public Iec104LinkHandler(LinkRole role, Iec104LinkConfig config, LinkEventListener listener,
                             Iec104ProtocolConfig protocolConfig, int maxQueuedFrames) {
        if (role == null || config == null || listener == null) {
            throw new IllegalArgumentException("role、config、listener 均不能为空");
        }
        if (maxQueuedFrames < 1) {
            throw new IllegalArgumentException("maxQueuedFrames 必须大于 0");
        }
        this.role = role;
        this.config = config;
        this.protocolConfig = protocolConfig == null ? Iec104ProtocolConfig.DEFAULT : protocolConfig;
        this.listener = listener;
        this.maxQueuedFrames = maxQueuedFrames;
        this.parser = new APDUParser(this.protocolConfig);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        this.ctx = ctx;
        LinkState initial = role == LinkRole.CLIENT ? LinkState.WAIT_STARTDT_CON : LinkState.WAIT_STARTDT_ACT;
        transition(ctx, initial);
        restartT3(ctx);
        if (role == LinkRole.CLIENT) {
            writeUFrame(ctx, UFrameControlType.STARTDT_C);
            transition(ctx, LinkState.WAIT_STARTDT_CON);
        }
        super.channelActive(ctx);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, byte[] msg) {
        AIec104Frame frame;
        try {
            frame = parser.analysis(msg);
        } catch (ParserException e) {
            fail(ctx, "APDU 解析失败: " + e.getMessage(), e);
            return;
        }
        if (frame == null) {
            fail(ctx, "无法识别的 APDU 控制域", null);
            return;
        }

        cancelT3Ack();
        restartT3(ctx);

        if (frame instanceof IIec104Frame) {
            onIFrame(ctx, (IIec104Frame) frame);
        } else if (frame instanceof SIec104Frame) {
            onSFrame(ctx, (SIec104Frame) frame);
        } else if (frame instanceof UIec104Frame) {
            onUFrame(ctx, (UIec104Frame) frame);
        } else {
            fail(ctx, "未知帧类型: " + frame.getFrameType(), null);
        }
    }

    private void onIFrame(ChannelHandlerContext ctx, IIec104Frame frame) {
        if (state != LinkState.ACTIVE && !(state == LinkState.STOPDT_PENDING && stopDtInitiatedByUs)) {
            fail(ctx, "非数据传输状态收到 I 帧: " + state, null);
            return;
        }
        int sendSeq = frame.getSendNo() & 0x7fff;
        if (sendSeq != vR) {
            fail(ctx, "I 帧发送序号错乱: 期望 " + vR + ", 实际 " + sendSeq, null);
            return;
        }
        int recvAck = frame.getReceiveNo() & 0x7fff;
        if (!isValidAck(recvAck)) {
            fail(ctx, "I 帧接收序号确认越界: " + recvAck + ", 当前 V(S)=" + vS, null);
            return;
        }

        vA = recvAck;
        vR = (vR + 1) % MODULO;
        scheduleT1(ctx);
        flushPendingFrames(ctx);

        try {
            listener.onFrame(frame);
        } catch (Throwable t) {
            fail(ctx, "业务处理异常: " + t.getMessage(), t);
            return;
        }

        int unconfirmedReceived = seqDiff(vR, ackR);
        if (unconfirmedReceived >= config.getW()) {
            sendSFrame(ctx);
        } else if (unconfirmedReceived > 0) {
            scheduleT2(ctx);
        }
    }

    private void onSFrame(ChannelHandlerContext ctx, SIec104Frame frame) {
        if (state != LinkState.ACTIVE && state != LinkState.STOPDT_PENDING) {
            fail(ctx, "非数据传输状态收到 S 帧: " + state, null);
            return;
        }
        int recvAck = frame.getReceiveNo() & 0x7fff;
        if (!isValidAck(recvAck)) {
            fail(ctx, "S 帧接收序号确认越界: " + recvAck + ", 当前 V(S)=" + vS, null);
            return;
        }
        vA = recvAck;
        scheduleT1(ctx);
        flushPendingFrames(ctx);
        if (state == LinkState.STOPDT_PENDING && !stopDtInitiatedByUs && seqDiff(vS, vA) == 0) {
            writeUFrame(ctx, UFrameControlType.STOPDT_V);
            transition(ctx, LinkState.STOPPED);
        }
    }

    private void onUFrame(ChannelHandlerContext ctx, UIec104Frame frame) {
        UFrameControlType function = frame.getFunction();
        if (function == null) {
            fail(ctx, "无法识别的 U 帧功能码", null);
            return;
        }
        switch (function) {
            case TESTFR_C:
                writeUFrame(ctx, UFrameControlType.TESTFR_V);
                break;
            case TESTFR_V:
                break;
            case STARTDT_C:
                writeUFrame(ctx, UFrameControlType.STARTDT_V);
                if (state != LinkState.ACTIVE) {
                    transition(ctx, LinkState.ACTIVE);
                }
                break;
            case STARTDT_V:
                if (state == LinkState.WAIT_STARTDT_CON || state == LinkState.STOPPED) {
                    transition(ctx, LinkState.ACTIVE);
                } else {
                    fail(ctx, "非预期 STARTDT_V，当前状态 " + state, null);
                }
                break;
            case STOPDT_C:
                handleRemoteStopDt(ctx);
                break;
            case STOPDT_V:
                if (state == LinkState.STOPDT_PENDING && stopDtInitiatedByUs) {
                    cancelT1();
                    transition(ctx, LinkState.STOPPED);
                } else {
                    fail(ctx, "非预期 STOPDT_V，当前状态 " + state, null);
                }
                break;
            default:
                fail(ctx, "未处理的 U 帧功能: " + function, null);
        }
    }

    /**
     * 对端发起 STOPDT_C：先补发 S 帧确认已收到的 I 帧，
     * 等本端未确认 I 帧全部被确认后再回 STOPDT_V 并进入 STOPPED。
     */
    private void handleRemoteStopDt(ChannelHandlerContext ctx) {
        stopDtInitiatedByUs = false;
        cancelT2();
        if (seqDiff(vR, ackR) > 0) {
            sendSFrame(ctx);
        }
        if (seqDiff(vS, vA) == 0) {
            cancelT1();
            writeUFrame(ctx, UFrameControlType.STOPDT_V);
            transition(ctx, LinkState.STOPPED);
        } else {
            transition(ctx, LinkState.STOPDT_PENDING);
        }
    }

    /**
     * 发送一个业务帧（I/S/U）。线程安全：非 EventLoop 线程调用会自动投递。
     * <p>
     * I 帧在发送窗口（k）有空位且队列为空时立即发出；窗口已满或前面仍有排队帧时
     * 进入发送队列，待对端确认推动 V(A) 前移后按 FIFO 自动续发；队列达到上限才拒绝。
     *
     * @return true 表示已写出或已进入发送队列；false 表示链路未激活、发送队列已满或帧类型非法，
     *         具体原因通过 {@link LinkEventListener#onError(String, Throwable)} 回调
     */
    public boolean send(AIec104Frame frame) {
        if (frame == null) {
            throw new IllegalArgumentException("帧不能为空");
        }
        ChannelHandlerContext current = this.ctx;
        if (current == null || closed) {
            listener.onError("链路未建立或已关闭，无法发送帧", null);
            return false;
        }
        if (current.executor().inEventLoop()) {
            return doSend(current, frame);
        }
        current.executor().execute(() -> doSend(current, frame));
        return true;
    }

    private boolean doSend(ChannelHandlerContext ctx, AIec104Frame frame) {
        if (closed) {
            listener.onError("链路已关闭，无法发送帧", null);
            return false;
        }
        if (frame instanceof IIec104Frame) {
            if (state != LinkState.ACTIVE) {
                listener.onError("链路未激活(" + state + ")，不能发送 I 帧", null);
                return false;
            }
            if (pendingFrames.isEmpty() && seqDiff(vS, vA) < config.getK()) {
                writeIFrame(ctx, (IIec104Frame) frame);
                return true;
            }
            if (pendingFrames.size() >= maxQueuedFrames) {
                listener.onError("发送队列已满（上限 " + maxQueuedFrames + " 帧），等待对端确认", null);
                return false;
            }
            pendingFrames.addLast((IIec104Frame) frame);
            return true;
        }
        if (frame instanceof SIec104Frame) {
            if (state != LinkState.ACTIVE && state != LinkState.STOPDT_PENDING) {
                listener.onError("链路状态(" + state + ")下不能发送 S 帧", null);
                return false;
            }
            SIec104Frame sFrame = (SIec104Frame) frame;
            sFrame.setReceiveNo((short) vR);
            ackR = vR;
            cancelT2();
            writeAndFlush(ctx, sFrame.encode());
            return true;
        }
        if (frame instanceof UIec104Frame) {
            UFrameControlType function = ((UIec104Frame) frame).getFunction();
            if (function == null) {
                listener.onError("U 帧功能码为空", null);
                return false;
            }
            writeAndFlush(ctx, frame.encode());
            if (function == UFrameControlType.STARTDT_C) {
                stopDtInitiatedByUs = false;
                transition(ctx, LinkState.WAIT_STARTDT_CON);
            } else if (function == UFrameControlType.STOPDT_C) {
                stopDtInitiatedByUs = true;
                transition(ctx, LinkState.STOPDT_PENDING);
            }
            return true;
        }
        listener.onError("不支持发送的帧类型: " + frame.getFrameType(), null);
        return false;
    }

    /** 发送原始帧字节（绕过序号与窗口检查，供协议调试与异常帧测试使用） */
    public boolean sendRaw(final byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            listener.onError("原始帧不能为空", null);
            return false;
        }
        final ChannelHandlerContext current = this.ctx;
        if (current == null || closed) {
            listener.onError("链路未建立或已关闭，无法发送原始帧", null);
            return false;
        }
        Runnable task = () -> {
            if (!closed) {
                writeAndFlush(current, bytes);
            }
        };
        if (current.executor().inEventLoop()) {
            task.run();
        } else {
            current.executor().execute(task);
        }
        return true;
    }

    /** 客户端主动发起 STARTDT 握手 */
    public boolean startDataTransfer() {
        return send(uFrame(UFrameControlType.STARTDT_C));
    }

    /** 客户端主动发起 STOPDT 收尾 */
    public boolean stopDataTransfer() {
        return send(uFrame(UFrameControlType.STOPDT_C));
    }

    public static UIec104Frame uFrame(UFrameControlType function) {
        UIec104Frame frame = new UIec104Frame();
        frame.setFunction(function);
        return frame;
    }

    private void sendSFrame(ChannelHandlerContext ctx) {
        SIec104Frame sFrame = new SIec104Frame();
        sFrame.setReceiveNo((short) vR);
        ackR = vR;
        cancelT2();
        writeAndFlush(ctx, sFrame.encode());
    }

    /**
     * 实际写出一个 I 帧：写入当前 V(S)/V(R)、推进 V(S)、启动 t1。
     * 调用前需保证链路处于 ACTIVE 且发送窗口有空位。
     */
    private void writeIFrame(ChannelHandlerContext ctx, IIec104Frame iFrame) {
        iFrame.setConfig(protocolConfig);
        iFrame.setSendNo((short) vS);
        iFrame.setReceiveNo((short) vR);
        vS = (vS + 1) % MODULO;
        ackR = vR;
        cancelT2();
        writeAndFlush(ctx, iFrame.encode());
        scheduleT1(ctx);
    }

    /**
     * 按 FIFO 续发队列中排队的 I 帧，直到队列为空或发送窗口再次填满。
     */
    private void flushPendingFrames(ChannelHandlerContext ctx) {
        while (state == LinkState.ACTIVE
                && !pendingFrames.isEmpty()
                && seqDiff(vS, vA) < config.getK()) {
            writeIFrame(ctx, pendingFrames.pollFirst());
        }
    }

    private void writeUFrame(ChannelHandlerContext ctx, UFrameControlType function) {
        writeAndFlush(ctx, uFrame(function).encode());
    }

    private void writeAndFlush(ChannelHandlerContext ctx, byte[] bytes) {
        restartT3(ctx);
        ctx.writeAndFlush(bytes);
    }

    private boolean isValidAck(int recvAck) {
        return seqDiff(recvAck, vA) <= seqDiff(vS, vA);
    }

    /** 模 32768 序号差，结果恒在 0..32767 */
    public static int seqDiff(int a, int b) {
        return (a - b + MODULO) % MODULO;
    }

    private void scheduleT1(ChannelHandlerContext ctx) {
        cancelT1();
        if (seqDiff(vS, vA) == 0) {
            return;
        }
        t1Future = ctx.executor().schedule(() -> {
            t1Future = null;
            if (seqDiff(vS, vA) > 0) {
                fail(ctx, "t1 超时：发送后 " + config.getT1() + "ms 内未收到确认", null);
            }
        }, config.getT1(), TimeUnit.MILLISECONDS);
    }

    private void scheduleT2(ChannelHandlerContext ctx) {
        if (t2Future != null && !t2Future.isDone()) {
            return;
        }
        t2Future = ctx.executor().schedule(() -> {
            t2Future = null;
            if (seqDiff(vR, ackR) > 0 && (state == LinkState.ACTIVE || state == LinkState.STOPDT_PENDING)) {
                sendSFrame(ctx);
            }
        }, config.getT2(), TimeUnit.MILLISECONDS);
    }

    private void restartT3(ChannelHandlerContext ctx) {
        cancelT3();
        t3Future = ctx.executor().schedule(() -> {
            t3Future = null;
            if (closed || state == LinkState.CLOSED) {
                return;
            }
            if (t3AckFuture != null && !t3AckFuture.isDone()) {
                fail(ctx, "t3 探活超时：上一次 TESTFR_C 尚未收到应答", null);
                return;
            }
            writeUFrame(ctx, UFrameControlType.TESTFR_C);
            t3AckFuture = ctx.executor().schedule(() -> {
                t3AckFuture = null;
                if (!closed && state != LinkState.CLOSED) {
                    fail(ctx, "t3 探活无响应：TESTFR_C 发出后 " + config.getT1() + "ms 未收到应答", null);
                }
            }, config.getT1(), TimeUnit.MILLISECONDS);
        }, config.getT3(), TimeUnit.MILLISECONDS);
    }

    private void transition(ChannelHandlerContext ctx, LinkState newState) {
        LinkState oldState = this.state;
        if (oldState == newState) {
            return;
        }
        this.state = newState;
        listener.onStateChanged(oldState, newState);
        if (newState == LinkState.ACTIVE) {
            flushPendingFrames(ctx);
        }
    }

    private void fail(ChannelHandlerContext ctx, String message, Throwable cause) {
        if (closed) {
            return;
        }
        log.warn("IEC104 链路关闭: {}", message);
        listener.onError(message, cause);
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        cleanup();
        super.channelInactive(ctx);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) throws Exception {
        cleanup();
        super.handlerRemoved(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        fail(ctx, "通道异常: " + cause.getMessage(), cause);
    }

    private void cleanup() {
        cancelT1();
        cancelT2();
        cancelT3();
        cancelT3Ack();
        int dropped = pendingFrames.size();
        pendingFrames.clear();
        if (!closed) {
            closed = true;
            LinkState old = state;
            state = LinkState.CLOSED;
            listener.onStateChanged(old, LinkState.CLOSED);
            if (dropped > 0) {
                listener.onError("链路已关闭，发送队列中 " + dropped + " 帧未发出已丢弃", null);
            }
            listener.onClosed();
        }
        this.ctx = null;
    }

    private void cancelT1() {
        if (t1Future != null) {
            t1Future.cancel(false);
            t1Future = null;
        }
    }

    private void cancelT2() {
        if (t2Future != null) {
            t2Future.cancel(false);
            t2Future = null;
        }
    }

    private void cancelT3() {
        if (t3Future != null) {
            t3Future.cancel(false);
            t3Future = null;
        }
    }

    private void cancelT3Ack() {
        if (t3AckFuture != null) {
            t3AckFuture.cancel(false);
            t3AckFuture = null;
        }
    }

    public LinkState getState() {
        return state;
    }

    public int getVS() {
        return vS;
    }

    public int getVR() {
        return vR;
    }

    public int getVA() {
        return vA;
    }

    public Iec104LinkConfig getConfig() {
        return config;
    }

    public Iec104ProtocolConfig getProtocolConfig() {
        return protocolConfig;
    }

    /** 当前排队等待发送的 I 帧数量（窗口有空位时会在确认到达后自动发出） */
    public int getPendingFrameCount() {
        return pendingFrames.size();
    }

    /** 发送队列上限（帧数） */
    public int getMaxQueuedFrames() {
        return maxQueuedFrames;
    }
}
