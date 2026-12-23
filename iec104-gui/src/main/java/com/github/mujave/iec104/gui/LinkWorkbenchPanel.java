package com.github.mujave.iec104.gui;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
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
import com.github.mujave.iec104.core.parser.frame.DoublePointRemoteControl;
import com.github.mujave.iec104.core.parser.frame.IIec104Frame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;
import com.github.mujave.iec104.core.parser.frame.RemoteDebug;
import com.github.mujave.iec104.core.parser.frame.SinglePointRemoteControl;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 联调工作台：可切换从站（TCP Server）/ 主站（TCP Client）模式，
 * 配置链路参数与 ASDU 字段长度，实时显示收发报文的中文解析结果并发送测试帧。
 */
public class LinkWorkbenchPanel extends JPanel {

    private final JRadioButton serverRadio = new JRadioButton("从站模式 (TCP Server)", true);
    private final JRadioButton clientRadio = new JRadioButton("主站模式 (TCP Client)", false);
    private final JLabel hostLabel = new JLabel("绑定地址:");
    private final JTextField hostField = new JTextField("0.0.0.0", 14);
    private final JTextField portField = new JTextField("2404", 6);
    private final JTextField kField = new JTextField("12", 4);
    private final JTextField wField = new JTextField("8", 4);
    private final JTextField t1Field = new JTextField("15", 4);
    private final JTextField t2Field = new JTextField("10", 4);
    private final JTextField t3Field = new JTextField("20", 4);
    private final JComboBox<String> cotLen = new JComboBox<>(new String[]{"2", "1"});
    private final JComboBox<String> caLen = new JComboBox<>(new String[]{"2", "1"});
    private final JComboBox<String> ioaLen = new JComboBox<>(new String[]{"3", "2", "1", "4"});
    private final JCheckBox autoRespondCheck = new JCheckBox("从站自动应答总召唤/对时", true);

    private final JButton startBtn = new JButton("启动监听 / 连接");
    private final JButton stopBtn = new JButton("停止");
    private final JButton clearBtn = new JButton("清空日志");
    private final JLabel stateLabel = new JLabel("链路状态: 未启动");

    private final JTextArea trafficArea = new JTextArea(24, 62);
    private final DefaultComboBoxModel<String> channelModel = new DefaultComboBoxModel<>();
    private final JComboBox<String> channelCombo = new JComboBox<>(channelModel);
    private final Map<String, Channel> channelMap = new ConcurrentHashMap<>();

    private final JTextField rawHexField = new JTextField(30);
    private final JComboBox<Ti> tiCombo = new JComboBox<>(new Ti[]{
            Ti.M_SP_NA_1, Ti.M_DP_NA_1, Ti.M_ME_NA_1, Ti.M_ME_NC_1,
            Ti.C_IC_NA_1, Ti.C_CS_NA_1, Ti.C_SC_NA_1, Ti.C_RD_NA_1});
    private final JComboBox<Cot> cotCombo = new JComboBox<>(new Cot[]{
            Cot.SPONT, Cot.PER_CYC, Cot.ACT, Cot.ACTCON, Cot.REQ});
    private final JTextField ioaField = new JTextField("100", 8);
    private final JTextField valueField = new JTextField("1", 10);
    private final JLabel valueHintLabel = new JLabel("值 / QDS:");

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel listenChannel;
    private volatile boolean running;
    private Iec104LinkConfig linkConfig;
    private Iec104ProtocolConfig protocolConfig;

    public LinkWorkbenchPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(buildTopPanel(), BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildTrafficPanel(), buildSendPanel());
        split.setResizeWeight(0.66);
        split.setDividerLocation(620);
        add(split, BorderLayout.CENTER);

        ButtonGroup group = new ButtonGroup();
        group.add(serverRadio);
        group.add(clientRadio);
        serverRadio.addActionListener(e -> {
            hostLabel.setText("绑定地址:");
            hostField.setText("0.0.0.0");
        });
        clientRadio.addActionListener(e -> {
            hostLabel.setText("远端主机:");
            hostField.setText("127.0.0.1");
        });
        stopBtn.setEnabled(false);
        startBtn.addActionListener(e -> start());
        stopBtn.addActionListener(e -> stop());
        clearBtn.addActionListener(e -> trafficArea.setText(""));
    }

    private JPanel buildTopPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createTitledBorder("链路参数"));

        JPanel modeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        modeRow.add(serverRadio);
        modeRow.add(clientRadio);
        modeRow.add(autoRespondCheck);
        panel.add(modeRow, BorderLayout.NORTH);

        JPanel paramRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        paramRow.add(hostLabel);
        paramRow.add(hostField);
        paramRow.add(new JLabel("端口:"));
        paramRow.add(portField);
        paramRow.add(new JLabel("k:"));
        paramRow.add(kField);
        paramRow.add(new JLabel("w:"));
        paramRow.add(wField);
        paramRow.add(new JLabel("t1(s):"));
        paramRow.add(t1Field);
        paramRow.add(new JLabel("t2(s):"));
        paramRow.add(t2Field);
        paramRow.add(new JLabel("t3(s):"));
        paramRow.add(t3Field);
        paramRow.add(new JLabel("CoT:"));
        paramRow.add(cotLen);
        paramRow.add(new JLabel("CA:"));
        paramRow.add(caLen);
        paramRow.add(new JLabel("IOA:"));
        paramRow.add(ioaLen);
        panel.add(paramRow, BorderLayout.CENTER);

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        actionRow.add(startBtn);
        actionRow.add(stopBtn);
        actionRow.add(clearBtn);
        actionRow.add(stateLabel);
        panel.add(actionRow, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildTrafficPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBorder(BorderFactory.createTitledBorder("实时收发报文（中文协议解析）"));
        trafficArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        trafficArea.setEditable(false);
        trafficArea.setBackground(new Color(250, 250, 250));
        panel.add(new JScrollPane(trafficArea), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildSendPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createTitledBorder("报文发送"));

        JPanel channelRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        channelRow.add(new JLabel("活动通道:"));
        channelRow.add(channelCombo);
        panel.add(channelRow, BorderLayout.NORTH);

        // 垂直流式布局：每行按自身首选高度排列，不再被 BoxLayout 拉伸出大片空白
        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        JPanel uRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        uRow.add(new JLabel("U 帧控制:"));
        JButton startDt = new JButton("STARTDT_C");
        JButton stopDt = new JButton("STOPDT_C");
        JButton testFr = new JButton("TESTFR_C");
        uRow.add(startDt);
        uRow.add(stopDt);
        uRow.add(testFr);
        uRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        addCompact(body, uRow);

        JPanel rawRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        rawRow.add(new JLabel("原始帧(Hex):"));
        rawRow.add(rawHexField);
        JButton sendRaw = new JButton("发送");
        rawRow.add(sendRaw);
        rawRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        addCompact(body, rawRow);

        JPanel iBox = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.weightx = 1.0; gbc.weighty = 1.0;
        iBox.setBorder(BorderFactory.createTitledBorder("快捷构造 I 帧"));
        
        gbc.gridwidth = 1; gbc.gridheight = 1;  
        gbc.gridx = 0;  gbc.gridy = 0;gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.WEST;gbc.insets = new Insets(0, 0, 5, 0);
        iBox.add(new JLabel("类型标识 TI:"),gbc);
        gbc.gridwidth = 2; gbc.gridheight = 1;  
        gbc.gridx = 1;  gbc.gridy = 0;gbc.fill = GridBagConstraints.BOTH;
        iBox.add(tiCombo,gbc);
        gbc.gridwidth = 1; gbc.gridheight = 1;  
        gbc.gridx = 0;  gbc.gridy = 1;gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.WEST;gbc.insets = new Insets(0, 0, 5, 0);
        iBox.add(new JLabel("传送原因 CoT:"),gbc);
        gbc.gridwidth = 2; gbc.gridheight = 1;  
        gbc.gridx = 1;  gbc.gridy = 1;gbc.fill = GridBagConstraints.BOTH;
        iBox.add(cotCombo,gbc);
        gbc.gridwidth = 1; gbc.gridheight = 1;  
        gbc.gridx = 0;  gbc.gridy = 2;gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.WEST;gbc.insets = new Insets(0, 0, 5, 0);
        iBox.add(new JLabel("信息对象地址 IOA:"),gbc);
        gbc.gridwidth = 2; gbc.gridheight = 1;  
        gbc.gridx = 1;  gbc.gridy = 2;gbc.fill = GridBagConstraints.BOTH;
        iBox.add(ioaField,gbc);
        gbc.gridwidth = 1; gbc.gridheight = 1;  
        gbc.gridx = 0;  gbc.gridy = 3;gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.WEST;
        iBox.add(valueHintLabel,gbc);
        gbc.gridwidth = 2; gbc.gridheight = 1;  
        gbc.gridx = 1;  gbc.gridy = 3;gbc.fill = GridBagConstraints.BOTH;
        iBox.add(valueField,gbc);
        addCompact(body, iBox);

        JButton sendI = new JButton("发送 I 帧");
        sendI.setAlignmentX(Component.LEFT_ALIGNMENT);
        addCompact(body, sendI);

        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        panel.add(scroll, BorderLayout.CENTER);

        startDt.addActionListener(e -> sendU(UFrameControlType.STARTDT_C));
        stopDt.addActionListener(e -> sendU(UFrameControlType.STOPDT_C));
        testFr.addActionListener(e -> sendU(UFrameControlType.TESTFR_C));
        sendRaw.addActionListener(e -> {
            try {
                byte[] bytes = HexUtils.decode(rawHexField.getText());
                Iec104LinkHandler handler = selectedHandler();
                if (handler == null) {
                    return;
                }
                boolean ok = handler.sendRaw(bytes);
                appendLog((ok ? "→ 发送原始帧: " : "! 原始帧发送被拒绝: ") + HexUtils.format(bytes));
            } catch (Exception ex) {
                appendLog("! 发送失败: " + ex.getMessage());
            }
        });
        sendI.addActionListener(e -> sendQuickIFrame());
        tiCombo.addActionListener(e -> applyTiDefault((Ti) tiCombo.getSelectedItem()));
        applyTiDefault((Ti) tiCombo.getSelectedItem());
        return panel;
    }

    /** 限制组件最大高度为首选高度，避免垂直 BoxLayout 拉伸产生空白 */
    private static void addCompact(JPanel parent, JComponent component) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        parent.add(component);
    }

    /** 切换 TI 时给出该类型对应的默认值与输入提示，避免值格式不匹配导致构造失败 */
    private void applyTiDefault(Ti ti) {
        if (ti == null) {
            return;
        }
        switch (ti) {
            case C_IC_NA_1:
                valueHintLabel.setText("QDS(召唤限定词):");
                valueField.setText("20");
                cotCombo.setSelectedItem(Cot.ACT);
                break;
            case C_CS_NA_1:
                valueHintLabel.setText("时间(空=当前):");
                valueField.setText("");
                cotCombo.setSelectedItem(Cot.ACT);
                break;
            case M_ME_NC_1:
            case C_RD_NA_1:
                valueHintLabel.setText("短浮点值:");
                valueField.setText("3.25");
                break;
            case C_SC_NA_1:
                valueHintLabel.setText("命令字节(0x80=选择):");
                valueField.setText("128");
                cotCombo.setSelectedItem(Cot.ACT);
                break;
            default:
                valueHintLabel.setText("值 / QDS:");
                valueField.setText("1");
                break;
        }
    }

    private void start() {
        if (running) {
            return;
        }
        try {
            linkConfig = new Iec104LinkConfig(
                    Integer.parseInt(kField.getText().trim()),
                    Integer.parseInt(wField.getText().trim()),
                    Integer.parseInt(t1Field.getText().trim()) * 1000,
                    Integer.parseInt(t2Field.getText().trim()) * 1000,
                    Integer.parseInt(t3Field.getText().trim()) * 1000);
            protocolConfig = new Iec104ProtocolConfig(
                    Integer.parseInt((String) cotLen.getSelectedItem()),
                    Integer.parseInt((String) caLen.getSelectedItem()),
                    Integer.parseInt((String) ioaLen.getSelectedItem()));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "参数错误: " + ex.getMessage(), "参数校验失败", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "端口必须为数字", "参数校验失败", JOptionPane.ERROR_MESSAGE);
            return;
        }

        final Iec104LinkConfig linkCfg = linkConfig;
        final Iec104ProtocolConfig protoCfg = protocolConfig;
        final boolean isServer = serverRadio.isSelected();
        final LinkRole role = isServer ? LinkRole.SERVER : LinkRole.CLIENT;

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                bossGroup = new NioEventLoopGroup(1);
                workerGroup = new NioEventLoopGroup(2);
                if (isServer) {
                    ServerBootstrap sb = new ServerBootstrap();
                    sb.group(bossGroup, workerGroup)
                            .channel(NioServerSocketChannel.class)
                            .childHandler(new Iec104NettyChannelInitializer(role, linkCfg,
                                    (com.github.mujave.iec104.core.link.LinkEventListenerFactory) ch -> createListener(ch),
                                    protoCfg));
                    listenChannel = sb.bind(host, port).sync().channel();
                    appendLog("■ 从站已启动，监听 " + host + ":" + port + "  " + protoCfg);
                } else {
                    Bootstrap cb = new Bootstrap();
                    cb.group(workerGroup)
                            .channel(NioSocketChannel.class)
                            .handler(new Iec104NettyChannelInitializer(role, linkCfg,
                                    (com.github.mujave.iec104.core.link.LinkEventListenerFactory) ch -> createListener(ch),
                                    protoCfg));
                    listenChannel = cb.connect(host, port).sync().channel();
                    registerChannel(listenChannel);
                    appendLog("■ 主站已连接 " + host + ":" + port + "  " + protoCfg);
                }
                return true;
            }

            @Override
            protected void done() {
                try {
                    if (get()) {
                        running = true;
                        startBtn.setEnabled(false);
                        stopBtn.setEnabled(true);
                        setFieldsEnabled(false);
                    }
                } catch (Exception ex) {
                    appendLog("! 启动失败: " + ex.getCause().getMessage());
                    cleanupGroups();
                }
            }
        }.execute();
    }

    private void stop() {
        if (!running) {
            return;
        }
        running = false;
        appendLog("■ 正在停止链路...");
        for (Channel ch : new ArrayList<>(channelMap.values())) {
            ch.close();
        }
        if (listenChannel != null) {
            listenChannel.close();
        }
        cleanupGroups();
        SwingUtilities.invokeLater(() -> {
            channelModel.removeAllElements();
            channelMap.clear();
            stateLabel.setText("链路状态: 未启动");
            startBtn.setEnabled(true);
            stopBtn.setEnabled(false);
            setFieldsEnabled(true);
        });
    }

    private void setFieldsEnabled(boolean enabled) {
        serverRadio.setEnabled(enabled);
        clientRadio.setEnabled(enabled);
        hostField.setEnabled(enabled);
        portField.setEnabled(enabled);
        kField.setEnabled(enabled);
        wField.setEnabled(enabled);
        t1Field.setEnabled(enabled);
        t2Field.setEnabled(enabled);
        t3Field.setEnabled(enabled);
        cotLen.setEnabled(enabled);
        caLen.setEnabled(enabled);
        ioaLen.setEnabled(enabled);
    }

    private void cleanupGroups() {
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        bossGroup = null;
        workerGroup = null;
        listenChannel = null;
    }

    private LinkEventListener createListener(Channel channel) {
        String name = String.valueOf(channel.remoteAddress());
        registerChannel(channel);
        return new LinkEventListener() {
            @Override
            public void onFrame(AIec104Frame frame) {
                appendLog("← 接收 [" + name + "]\n" + frame.console());
                if (autoRespondCheck.isSelected() && serverRadio.isSelected()
                        && frame instanceof IIec104Frame) {
                    autoRespond((IIec104Frame) frame, channel);
                }
            }

            @Override
            public void onStateChanged(LinkState oldState, LinkState newState) {
                appendLog("● 状态 [" + name + "]: " + oldState + " -> " + newState);
                SwingUtilities.invokeLater(() -> stateLabel.setText("链路状态: " + newState));
            }

            @Override
            public void onError(String message, Throwable cause) {
                appendLog("! 错误 [" + name + "]: " + message);
            }

            @Override
            public void onClosed() {
                appendLog("○ 连接关闭 [" + name + "]");
                SwingUtilities.invokeLater(() -> {
                    channelModel.removeElement(name);
                    channelMap.remove(name);
                    if (channelModel.getSize() == 0) {
                        stateLabel.setText("链路状态: 无活动连接");
                    }
                });
            }
        };
    }

    private void autoRespond(IIec104Frame frame, Channel channel) {
        ASDUFrame asdu = frame.getAsdu();
        if (asdu == null || asdu.getTi() == null) {
            return;
        }
        Iec104LinkHandler handler = channel.attr(ChannelAttributeKey.LINK_HANDLER_KEY).get();
        if (handler == null) {
            return;
        }
        if (asdu.getTi() == Ti.C_IC_NA_1 && asdu.getCot() == Cot.ACT) {
            IIec104Frame resp = buildIIFrame(protocolConfig, Ti.C_IC_NA_1, Cot.ACTCON,
                    0, (short) 0x06, null, null);
            if (handler.send(resp)) {
                appendLog("→ 自动应答总召唤确认 (ACTCON)");
            }
        } else if (asdu.getTi() == Ti.C_CS_NA_1 && asdu.getCot() == Cot.ACT) {
            IIec104Frame resp = buildIIFrame(protocolConfig, Ti.C_CS_NA_1, Cot.ACTCON,
                    0, null, new Date(), null);
            if (handler.send(resp)) {
                appendLog("→ 自动应答对时确认 (ACTCON)");
            }
        }
    }

    private void registerChannel(Channel channel) {
        String name = String.valueOf(channel.remoteAddress());
        SwingUtilities.invokeLater(() -> {
            channelMap.put(name, channel);
            if (channelModel.getIndexOf(name) < 0) {
                channelModel.addElement(name);
            }
            channelCombo.setSelectedItem(name);
        });
    }

    private Iec104LinkHandler selectedHandler() {
        String selected = (String) channelCombo.getSelectedItem();
        Channel channel = selected == null ? null : channelMap.get(selected);
        if (channel == null) {
            appendLog("! 当前没有活动通道，请先启动服务并等待连接");
            return null;
        }
        Iec104LinkHandler handler = channel.attr(ChannelAttributeKey.LINK_HANDLER_KEY).get();
        if (handler == null) {
            appendLog("! 通道未安装链路状态机");
        }
        return handler;
    }

    private void sendU(UFrameControlType function) {
        Iec104LinkHandler handler = selectedHandler();
        if (handler != null) {
            boolean ok = handler.send(Iec104LinkHandler.uFrame(function));
            appendLog((ok ? "→ 发送 " : "! 发送被拒绝 ") + function);
        }
    }

    private void sendQuickIFrame() {
        try {
            Iec104LinkHandler handler = selectedHandler();
            if (handler == null) {
                return;
            }
            Ti ti = (Ti) tiCombo.getSelectedItem();
            Cot cot = (Cot) cotCombo.getSelectedItem();
            int ioa = Integer.parseInt(ioaField.getText().trim());
            String valueText = valueField.getText().trim();
            IIec104Frame frame = buildQuickFrame(ti, cot, ioa, valueText);
            boolean ok = handler.send(frame);
            if (ok) {
                int queued = handler.getPendingFrameCount();
                if (queued > 0) {
                    appendLog("→ I 帧已进入发送队列（排队 " + queued + " 帧，等待对端确认）: "
                            + ti.name() + " / " + cot.name());
                } else {
                    appendLog("→ 发送 I 帧: " + ti.name() + " / " + cot.name()
                            + "\n   " + HexUtils.format(frame.encode()));
                }
            } else {
                appendLog("! 发送 I 帧被拒绝: " + ti.name() + " / " + cot.name());
            }
        } catch (Exception ex) {
            appendLog("! 构造 I 帧失败: " + ex.getMessage());
        }
    }

    private IIec104Frame buildQuickFrame(Ti ti, Cot cot, int ioa, String valueText) {
        switch (ti) {
            case C_IC_NA_1:
            case C_RP_NA_1:
            case M_EI_NA_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        (short) Integer.parseInt(valueText), null, null);
            case C_CS_NA_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        null, valueText.isEmpty() ? new Date()
                                : DateUtil.parse(valueText, DatePattern.NORM_DATETIME_MS_PATTERN), null);

            case M_SP_NA_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        null, null, (short) Integer.parseInt(valueText));
            case M_DP_NA_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        null, null, (short) Integer.parseInt(valueText));
            case M_ME_NA_1:
            case M_ME_NB_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        null, null, (short) Integer.parseInt(valueText));
            case M_ME_NC_1:
            case C_RD_NA_1:
            case C_SE_NC_1:
                return buildIIFrame(protocolConfig, ti, cot, ioa,
                        null, null, Float.parseFloat(valueText));
            case C_SC_NA_1: {
                int v = Integer.parseInt(valueText);
                return buildIIFrame(protocolConfig, ti, cot, ioa, null, null,
                        new SinglePointRemoteControl((v & 0x80) != 0, v & 0x01));
            }
            case C_DC_NA_1: {
                int v = Integer.parseInt(valueText);
                return buildIIFrame(protocolConfig, ti, cot, ioa, null, null,
                        new DoublePointRemoteControl((v & 0x80) != 0, v & 0x03));
            }
            case C_RC_NA_1: {
                int v = Integer.parseInt(valueText);
                return buildIIFrame(protocolConfig, ti, cot, ioa, null, null,
                        new RemoteDebug((v & 0x80) != 0, v & 0x03));
            }
            default:
                return buildIIFrame(protocolConfig, ti, cot, ioa, null, null, (short) Integer.parseInt(valueText));
        }
    }

    private static IIec104Frame buildIIFrame(Iec104ProtocolConfig cfg, Ti ti, Cot cot, int ioa,
                                             Short qds, Date date, Object value) {
        InfoElement<?> element = InfoElement.builder()
                .address(ioa)
                .value(value)
                .qds(qds)
                .date(date)
                .build();
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(ti)
                .sq(false)
                .number((short) 1)
                .cot(cot)
                .address((short) 1)
                .infoElements(new ArrayList<>(java.util.Collections.singletonList(element)))
                .config(cfg)
                .build();
        IIec104Frame frame = new IIec104Frame();
        frame.setConfig(cfg);
        frame.setAsdu(asdu);
        return frame;
    }

    private void appendLog(String line) {
        String stamped = DateUtil.format(new Date(), "HH:mm:ss.SSS") + "  " + line;
        SwingUtilities.invokeLater(() -> {
            trafficArea.append(stamped + "\n");
            trafficArea.setCaretPosition(trafficArea.getDocument().getLength());
        });
    }
}
