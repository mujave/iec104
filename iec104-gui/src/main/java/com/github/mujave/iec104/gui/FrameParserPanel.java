package com.github.mujave.iec104.gui;

import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;

/**
 * 单条报文解析页：输入十六进制 APDU，按可配置字段长度输出中文解析结果。
 */
public class FrameParserPanel extends JPanel {

    private final JTextArea hexInput = new JTextArea(2, 60);
    private final JTextArea resultArea = new JTextArea(12, 60);
    private final JComboBox<String> cotLen = new JComboBox<>(new String[]{"2", "1"});
    private final JComboBox<String> caLen = new JComboBox<>(new String[]{"2", "1"});
    private final JComboBox<String> ioaLen = new JComboBox<>(new String[]{"3", "2", "1", "4"});

    public FrameParserPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel configBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        configBar.setBorder(BorderFactory.createTitledBorder("ASDU 字段长度配置"));
        configBar.add(new JLabel("CoT(字节):"));
        configBar.add(cotLen);
        configBar.add(new JLabel("公共地址(字节):"));
        configBar.add(caLen);
        configBar.add(new JLabel("IOA(字节):"));
        configBar.add(ioaLen);
        add(configBar, BorderLayout.NORTH);

        // 输入区:结果区 = 1:2（用分隔面板固定比例，避免首选尺寸影响分配）
        hexInput.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        hexInput.setLineWrap(true);
        hexInput.setWrapStyleWord(true);
        resultArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        resultArea.setEditable(false);
        resultArea.setBackground(new Color(250, 250, 250));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(hexInput), new JScrollPane(resultArea));
        split.setResizeWeight(1.0 / 3.0);
        split.setDividerSize(6);
        split.setOneTouchExpandable(true);
        SwingUtilities.invokeLater(() -> split.setDividerLocation(1.0 / 3.0));
        add(split, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        JButton parseBtn = new JButton("解析报文");
        JButton sampleBtn = new JButton("填入示例");
        JButton clearBtn = new JButton("清空");
        actions.add(sampleBtn);
        actions.add(clearBtn);
        actions.add(parseBtn);
        add(actions, BorderLayout.SOUTH);

        parseBtn.addActionListener((ActionEvent e) -> parse());
        sampleBtn.addActionListener((ActionEvent e) -> hexInput.setText(
                "68 0E 00 00 02 00 01 01 03 00 01 00 64 00 00 01"));
        clearBtn.addActionListener((ActionEvent e) -> {
            hexInput.setText("");
            resultArea.setText("");
        });
    }

    public Iec104ProtocolConfig getProtocolConfig() {
        return new Iec104ProtocolConfig(
                Integer.parseInt((String) cotLen.getSelectedItem()),
                Integer.parseInt((String) caLen.getSelectedItem()),
                Integer.parseInt((String) ioaLen.getSelectedItem()));
    }

    public void parse() {
        try {
            Iec104ProtocolConfig cfg = getProtocolConfig();
            AIec104Frame frame = ToolConverters.parseFrame(hexInput.getText(), cfg);
            byte[] bytes = HexUtils.decode(hexInput.getText());
            StringBuilder sb = new StringBuilder();
            sb.append("字段长度: ").append(cfg).append("\n");
            sb.append("原始报文: ").append(HexUtils.format(bytes)).append("\n");
            sb.append("报文长度: ").append(bytes.length).append(" 字节\n");
            sb.append("========================================\n");
            sb.append(frame.console());
            resultArea.setForeground(Color.BLACK);
            resultArea.setText(sb.toString());
        } catch (Exception ex) {
            resultArea.setForeground(new Color(180, 30, 30));
            resultArea.setText("解析失败: " + ex.getMessage());
        }
    }
}
