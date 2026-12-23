package com.github.mujave.iec104.core.net;

import cn.hutool.core.util.ReflectUtil;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.link.Iec104LinkConfig;
import com.github.mujave.iec104.core.link.Iec104LinkHandler;
import com.github.mujave.iec104.core.link.LinkEventListener;
import com.github.mujave.iec104.core.link.LinkEventListenerFactory;
import com.github.mujave.iec104.core.link.LinkRole;
import io.netty.channel.ChannelHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.bytes.ByteArrayDecoder;
import io.netty.handler.codec.bytes.ByteArrayEncoder;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.timeout.IdleStateHandler;

import java.util.concurrent.TimeUnit;

/**
 * 通道处理,相当于server关于通信的一个配置。
 * <p>
 * 提供两种模式：
 * <ul>
 * <li><b>链路状态机模式（推荐）</b>：通过 {@link #Iec104LinkHandler(LinkRole, LinkEventListener)}
 *     或 {@link #Iec104LinkHandler(LinkRole, Iec104LinkConfig, LinkEventListener)} 构造，
 *     自动安装 {@link Iec104LinkHandler}，由状态机维护 V(S)/V(R)、k/w 窗口与 t1/t2/t3 定时器。</li>
 * <li><b>兼容模式（已废弃）</b>：通过 {@link #Iec104NettyChannelInitializer(int, Class)} 构造，
 *     沿用外置 handlerClass 与 IdleStateHandler，仅做粘包拆包与 t3 空闲通知。</li>
 * </ul>
 *
 * @author 张雨
 * @date 2023/11/22 15:14
 */
public class Iec104NettyChannelInitializer extends ChannelInitializer<SocketChannel> {

    private int t3;
    private Class<? extends ChannelHandlerAdapter> handlerClass;

    private final boolean stateMachineMode;
    private final LinkRole role;
    private final Iec104LinkConfig config;
    private final Iec104ProtocolConfig protocolConfig;
    private final LinkEventListener listener;
    private final LinkEventListenerFactory listenerFactory;

    /**
     * 兼容旧用法的构造器：仅做粘包拆包与 IdleStateHandler(t3)，不维护 104 链路状态。
     *
     * @param t3           通道读取超时时间t3,单位秒
     * @param handlerClass 消息处理适配器类型
     * @deprecated 建议改用 {@link #Iec104NettyChannelInitializer(LinkRole, LinkEventListener)}
     */
    @Deprecated
    public Iec104NettyChannelInitializer(int t3, Class<? extends ChannelHandlerAdapter> handlerClass) {
        this.stateMachineMode = false;
        this.t3 = t3;
        this.handlerClass = handlerClass;
        this.role = null;
        this.config = null;
        this.protocolConfig = Iec104ProtocolConfig.DEFAULT;
        this.listener = null;
        this.listenerFactory = null;
    }

    /** 使用默认链路与字段长度参数构建状态机模式初始化器 */
    public Iec104NettyChannelInitializer(LinkRole role, LinkEventListener listener) {
        this(role, new Iec104LinkConfig(), listener, Iec104ProtocolConfig.DEFAULT);
    }

    /** 使用自定义链路参数构建状态机模式初始化器 */
    public Iec104NettyChannelInitializer(LinkRole role, Iec104LinkConfig config, LinkEventListener listener) {
        this(role, config, listener, Iec104ProtocolConfig.DEFAULT);
    }

    /** 使用自定义链路参数与 ASDU 字段长度配置构建状态机模式初始化器 */
    public Iec104NettyChannelInitializer(LinkRole role, Iec104LinkConfig config, LinkEventListener listener,
                                         Iec104ProtocolConfig protocolConfig) {
        if (role == null || config == null || listener == null) {
            throw new IllegalArgumentException("role、config、listener 均不能为空");
        }
        this.stateMachineMode = true;
        this.role = role;
        this.config = config;
        this.protocolConfig = protocolConfig == null ? Iec104ProtocolConfig.DEFAULT : protocolConfig;
        this.listener = listener;
        this.listenerFactory = null;
    }

    /** 按通道创建监听器的状态机模式初始化器（服务端多连接场景） */
    public Iec104NettyChannelInitializer(LinkRole role, Iec104LinkConfig config,
                                         LinkEventListenerFactory listenerFactory,
                                         Iec104ProtocolConfig protocolConfig) {
        if (role == null || config == null || listenerFactory == null) {
            throw new IllegalArgumentException("role、config、listenerFactory 均不能为空");
        }
        this.stateMachineMode = true;
        this.role = role;
        this.config = config;
        this.protocolConfig = protocolConfig == null ? Iec104ProtocolConfig.DEFAULT : protocolConfig;
        this.listener = null;
        this.listenerFactory = listenerFactory;
    }

    @Override
    protected void initChannel(SocketChannel channel) throws Exception {
        // 日志打印
        channel.pipeline().addLast(new LoggingHandler(LogLevel.DEBUG));
        // 粘包拆包处理,报文最大长度为255字节,长度标识占用一个字节并且位于第二字节所以就是偏移一个字节之后开始的下一个字节就是长度
        channel.pipeline().addLast(new LengthFieldBasedFrameDecoder(255, 1, 1));
        // 解码为字节数组
        channel.pipeline().addLast(new ByteArrayDecoder());
        // 编码为字节数组
        channel.pipeline().addLast(new ByteArrayEncoder());

        if (stateMachineMode) {
            LinkEventListener channelListener = listenerFactory != null
                    ? listenerFactory.create(channel) : listener;
            Iec104LinkHandler handler = new Iec104LinkHandler(role, config, channelListener, protocolConfig);
            channel.attr(ChannelAttributeKey.LINK_HANDLER_KEY).set(handler);
            channel.pipeline().addLast(handler);
        } else {
            // 在管道中添加我们自己的接收数据实现方法
            if (t3 > 0) {
                channel.pipeline().addLast(new IdleStateHandler(t3, 0, 0, TimeUnit.SECONDS));
            }
            channel.pipeline().addLast(ReflectUtil.newInstance(handlerClass));
        }
    }
}
