package com.github.mujave.iec104.gui;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.Date;

/**
 * CP56Time2a 时标转换页：7 字节十六进制 <-> 日期时间。
 */
public class TimeConverterPanel extends JPanel {

    private final JTextField hexField = new JTextField(28);
    private final JTextField dateField = new JTextField(28);
    private final JTextArea resultArea = new JTextArea(10, 60);

    public TimeConverterPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel top = new JPanel(new GridLayout(2, 1, 0, 8));
        top.setBorder(BorderFactory.createTitledBorder("CP56Time2a 双向转换"));

        JPanel hexRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        hexRow.add(new JLabel("7 字节 Hex →"));
        hexField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        hexRow.add(hexField);
        JButton hexToDate = new JButton("转日期时间");
        hexRow.add(hexToDate);
        top.add(hexRow);

        JPanel dateRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        dateRow.add(new JLabel("日期时间 → "));
        dateField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        dateField.setText(DateUtil.format(new Date(), DatePattern.NORM_DATETIME_MS_PATTERN));
        dateRow.add(dateField);
        JButton nowBtn = new JButton("填当前时间");
        JButton dateToHex = new JButton("转 CP56Time2a");
        dateRow.add(nowBtn);
        dateRow.add(dateToHex);
        top.add(dateRow);
        add(top, BorderLayout.NORTH);

        resultArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        resultArea.setEditable(false);
        resultArea.setBackground(new Color(250, 250, 250));
        add(new JScrollPane(resultArea), BorderLayout.CENTER);

        hexToDate.addActionListener((ActionEvent e) -> {
            try {
                String formatted = ToolConverters.time2aHexToDate(hexField.getText());
                byte[] bytes = HexUtils.decode(hexField.getText());
                resultArea.setForeground(Color.BLACK);
                resultArea.setText("CP56Time2a: " + HexUtils.format(bytes)
                        + "\n日期时间:   " + formatted
                        + "\n\n字节说明（小端）:\n"
                        + "  byte0~1: 毫秒 (ms = " + (((bytes[1] & 0xff) << 8) + (bytes[0] & 0xff)) + ")\n"
                        + "  byte2:   分钟 (" + (bytes[2] & 0x3f) + ")\n"
                        + "  byte3:   小时 (" + (bytes[3] & 0x1f) + ")\n"
                        + "  byte4:   星期(" + ((bytes[4] >> 5) & 0x07) + ") + 日(" + (bytes[4] & 0x1f) + ")\n"
                        + "  byte5:   月份 (" + (bytes[5] & 0x0f) + ")\n"
                        + "  byte6:   年份 (20" + (bytes[6] & 0x7f) + ")");
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        });

        dateToHex.addActionListener((ActionEvent e) -> {
            try {
                Date date = DateUtil.parse(dateField.getText(), DatePattern.NORM_DATETIME_MS_PATTERN);
                String hex = ToolConverters.dateToTime2aHex(date);
                hexField.setText(hex);
                resultArea.setForeground(Color.BLACK);
                resultArea.setText("输入时间:   " + DateUtil.format(date, DatePattern.NORM_DATETIME_MS_PATTERN)
                        + "\nCP56Time2a: " + HexUtils.format(HexUtils.decode(hex))
                        + "\n紧凑 Hex:   " + hex);
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        });

        nowBtn.addActionListener((ActionEvent e) ->
                dateField.setText(DateUtil.format(new Date(), DatePattern.NORM_DATETIME_MS_PATTERN)));
    }

    private void showError(String message) {
        resultArea.setForeground(new Color(180, 30, 30));
        resultArea.setText("转换失败: " + message);
    }
}
