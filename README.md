# 电网规约解析与组装

[![996.icu](https://img.shields.io/badge/link-996.icu-red.svg)](https://996.icu)
[![iec_analysis](https://badgen.net/badge/icon/iec?icon=github&label)](https://github.com/mujave/iec104)

## 项目简介

围绕 **IEC 104 规约（DL/T634.5104-2009）**，基于 Java 8 + Netty 实现，覆盖规约解析、报文组装、链路控制与图形化联调四块能力：

- **解析**：APCI / ASDU 中文解析（I/S/U 帧、传送原因、公共地址、信息元素、品质描述词、CP56Time2a 时标）
- **组装**：按类型标识符（TI）编码 ASDU，支持连续/不连续地址（SQ=0/1）批量元素
- **链路**：Netty 链路控制状态机，维护 V(S)/V(R)/V(A)、k/w 窗口、t1/t2/t3 定时器与发送队列
- **工具**：Swing 图形联调工具，可切换从站（TCP Server）/ 主站（TCP Client），附带报文解析、时标转换、短浮点转换、进制计算器

## 技术栈

| 依赖 | 版本 | 用途 |
|------|------|------|
| Java | 1.8 | 开发语言 |
| Netty | 4.1.111.Final | TCP 通信与流水线拆包/回包 |
| Hutool | 5.8.30 | 字节、日期工具 |
| Lombok | 1.18.30 | 简化代码 |
| Logback | 1.2.13 | 日志 |
| Swing | JDK 内置 | 图形联调工具 |

## 模块结构

```
iec104/
├── pom.xml                       # 父 POM
├── run-gui.bat                   # Windows 一键构建并启动 GUI
├── docs/                         # 规约解析文档
├── iec104-core/                  # 核心库
│   └── src/main/java/com/github/mujave/iec104/core/
│       ├── constant/             # Ti、Cot、FrameType、UFrameControlType 等
│       ├── parser/
│       │   ├── APDUParser.java / APCIParser.java / ASDUParser.java
│       │   ├── Iec104ProtocolConfig.java      # ASDU 字段长度配置
│       │   └── frame/                         # 帧模型与 codec（20 个 TI 编解码）
│       ├── link/                 # 链路状态机（Iec104LinkHandler、LinkState、Iec104LinkConfig…）
│       ├── net/                  # Iec104NettyChannelInitializer、ChannelAttributeKey
│       └── Iec104ParserFactory.java
└── iec104-gui/                   # Swing 联调工具（maven-shade 打可执行 fat jar）
    └── src/main/java/com/github/mujave/iec104/gui/
        ├── Iec104ToolApp.java        # 主窗口（5 个页签）
        ├── LinkWorkbenchPanel.java   # 联调工作台
        ├── FrameParserPanel.java     # 单条报文解析
        ├── TimeConverterPanel.java   # 时标转换
        ├── FloatConverterPanel.java  # 短浮点转换
        ├── RadixCalculatorPanel.java # 进制计算器
        ├── ToolConverters.java / HexUtils.java
```

## 功能特性

### 1. 协议层次

```
APDU = 68H | LEN | APCI(4) | ASDU
APCI = I 帧(发送序号/接收序号) / S 帧(接收序号) / U 帧(启动/停止/测试)
ASDU = TI(1) | SQ/NUM(1) | CoT(1..2) | CA(1..2) | [IOA(1..4) | 信息元素]...
```

- 解析结果可通过 `frame.console()` 输出中文可读文本
- 编码 `IIec104Frame.encode()` 生成完整 APDU 字节；`SQ=0` 时逐元素交织写入 IOA + 值，`SQ=1` 时只写首个 IOA

### 2. 支持的类型标识符（TI）

以下 20 个 TI 支持解析与编码回环：

| TI | 说明 |
|------|------|
| M_SP_NA_1 / M_DP_NA_1 | 单点 / 双点遥信 |
| M_SP_TB_1 / M_DP_TB_1 | 单点 / 双点遥信（带 CP56Time2a 时标） |
| M_ME_NA_1 / M_ME_NB_1 | 归一化 / 标度化遥测 |
| M_ME_NC_1 / M_ME_TF_1 | 短浮点遥测 / 短浮点遥测（带时标） |
| C_IC_NA_1 / C_RP_NA_1 / M_EI_NA_1 | 总召唤 / 复位进程 / 初始化结束 |
| C_CS_NA_1 | 时钟同步 / 读取命令 |
| C_SC_NA_1 / C_DC_NA_1 / C_RC_NA_1 | 遥控单命令 / 双命令 / 升降档命令 |
| C_RD_NA_1 / C_RD_NA_2 | 读单个参数 / 读多个参数 |
| C_SE_NB_1 / C_SE_NC_1 / C_SE_NA_2 | 标度化 / 短浮点 / 预置多个参数设置 |

其他 TI（`P_ME_*`、`F_*` 等）已在 `Ti` 枚举中定义但未内置 codec，解析会抛出 `ParserException`；可通过 `InfoElementCodecFactory.registerCustomCodec(InfoElementCodec)` 注册自定义编解码器扩展。

### 3. 可配置的 ASDU 字段长度

国标默认 CoT 2 字节、公共地址 2 字节、IOA 3 字节，部分厂家/省网细则存在 1 字节 CoT、1 字节公共地址、2 字节 IOA 等变体：

| 配置项 | 可选值 | 默认 |
|------|------|------|
| 传送原因 CoT | 1 / 2 | 2（1 字节时不携带发起方地址） |
| 公共地址 CA | 1 / 2 | 2 |
| 信息对象地址 IOA | 1..4 | 3 |

```java
Iec104ProtocolConfig config = new Iec104ProtocolConfig(1, 1, 2); // CoT 1、CA 1、IOA 2
APDUParser parser = Iec104ParserFactory.createParser(config);
```

该配置对解析器、`encode()` 与 `Iec104NettyChannelInitializer` 全程生效。

### 4. 链路控制状态机

| 状态 | 含义 |
|------|------|
| `CLOSED` | 未建立或已关闭 |
| `WAIT_STARTDT_ACT` | 服务端已接受 TCP 连接，等待对端 `STARTDT_C` |
| `WAIT_STARTDT_CON` | 主站已发出 `STARTDT_C`，等待 `STARTDT_V` |
| `ACTIVE` | 数据传输激活，可收发 I/S/U 帧 |
| `STOPDT_PENDING` | 停传收尾，等待本端已发出的 I 帧全部被确认后再回 `STOPDT_V` |
| `STOPPED` | 数据传输已停止，仅处理 U 帧 |

状态机职责：

- 维护 15 位序号（模 32768）：`V(S)` 发送序号、`V(R)` 期望接收序号、`V(A)` 已确认发送序号
- STARTDT 握手：从站收到 `STARTDT_C` 回 `STARTDT_V` 并进入 `ACTIVE`；主站连接后自动发 `STARTDT_C`
- `TESTFR_C` 自动回 `TESTFR_V`；`STOPDT_C` 区分本端/对端发起，先清空未确认 I 帧再停传
- 收到 I 帧累计达到 w 帧立即回 S 帧，否则由 t2 兜底；对端确认推动 `V(A)` 前移
- 发送窗口 k 满时 I 帧进入发送队列（默认上限 1024 帧，可配置），确认到达后 FIFO 自动续发；队列满才拒绝新帧并回调错误；链路关闭时未发出的排队帧会回调丢弃数量
- 序号错乱、确认越界、t1 确认超时、t3 探活无响应、解析失败等异常统一断链并回调 `onError`

### 5. 链路参数

| 参数 | 含义 | 默认 |
|------|------|------|
| k | 已发送但未收到确认的 I 帧最大数量（发送窗口） | 12 |
| w | 已接收但未确认的 I 帧达到该值立即发 S 帧 | 8 |
| t1 | 发出 I 帧后等待确认的超时时间 | 15s |
| t2 | 无数据报文时补发 S 帧的最长等待时间 | 10s |
| t3 | 链路空闲时发送 TESTFR_C 的间隔 | 20s |

约束：`1 ≤ w ≤ k ≤ 32767`，`t2 < t1 < t3`。

### 6. 图形联调工具（iec104-gui）

| 页签 | 功能 |
|------|------|
| 联调工作台 | 从站（TCP Server）/ 主站（TCP Client）模式切换；k、w、t1/t2/t3 与 CoT/CA/IOA 字段长度配置；U 帧（STARTDT_C / STOPDT_C / TESTFR_C）；快捷构造 I 帧（选 TI/CoT/IOA/值并按 TI 自动给默认值）；原始帧发送；实时显示链路状态与中文解析日志；从站可自动应答总召唤/对时 |
| 单条报文解析 | 输入十六进制报文，输出中文解析结果（输入与结果区高度约 1:2） |
| 时标转换 | 7 字节 CP56Time2a → 日期时间；日期时间 → CP56Time2a，可一键填当前时间 |
| 短浮点转换 | 十进制浮点 → 4 字节小端 Hex；小端 Hex → 十进制浮点（IEEE 754 单精度） |
| 进制计算器 | 32 位加/减/乘/除、与/或/异或、左/右移（支持任意输入进制），以及独立进制转换（输入值 + 源进制 → 十/十六/八/二进制） |

## 使用方式

### 解析报文

```java
import cn.hutool.core.util.HexUtil;
import com.github.mujave.iec104.core.Iec104ParserFactory;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;

public class Example {
    public static void main(String[] args) throws ParserException {
        APDUParser parser = Iec104ParserFactory.createParser();
        AIec104Frame frame = parser.analysis(HexUtil.decodeHex("680E0000000046010400010000000001"));
        System.out.println(frame.console());
    }
}
```

### 组装报文

```java
import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.IIec104Frame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;

import java.util.Collections;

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
frame.setAsdu(asdu);
byte[] apdu = frame.encode(); // 序号由链路状态机发送时自动填写
```

### 接入 Netty 链路

服务端（从站，多连接场景可改用 `LinkEventListenerFactory` 按通道创建监听器）：

```java
LinkEventListener listener = new LinkEventListener() {
    @Override
    public void onFrame(AIec104Frame frame) {
        System.out.println(frame.console());
    }

    @Override
    public void onError(String message, Throwable cause) {
        System.err.println("链路错误: " + message);
    }
};

EventLoopGroup boss = new NioEventLoopGroup(1);
EventLoopGroup worker = new NioEventLoopGroup();
ServerBootstrap server = new ServerBootstrap();
server.group(boss, worker)
      .channel(NioServerSocketChannel.class)
      .childHandler(new Iec104NettyChannelInitializer(
              LinkRole.SERVER,
              new Iec104LinkConfig(12, 8, 15_000, 10_000, 20_000),
              listener,
              Iec104ProtocolConfig.DEFAULT));
Channel serverChannel = server.bind(2404).sync().channel();
```

客户端（主站）：

```java
Bootstrap client = new Bootstrap();
client.group(worker)
      .channel(NioSocketChannel.class)
      .handler(new Iec104NettyChannelInitializer(LinkRole.CLIENT, new Iec104LinkConfig(), listener));
Channel channel = client.connect("127.0.0.1", 2404).sync().channel();

Iec104LinkHandler handler = channel.attr(ChannelAttributeKey.LINK_HANDLER_KEY).get();
// 连接建立后链路会自动发送 STARTDT_C，收到 STARTDT_V 进入 ACTIVE 即可发 I 帧
handler.send(frame); // 发送 I 帧；窗口满时自动进入发送队列
```

### 构建与测试

```bash
mvn clean test      # 60 个单元测试（core 54 + gui 6）
mvn clean package   # 产出 iec104-core jar 与 iec104-gui 可执行 fat jar
```

### 启动 GUI

双击 `run-gui.bat`（首次会自动构建），或手动执行：

```bash
mvn -q package -DskipTests
java -jar iec104-gui/target/iec104-gui-4.0.0.jar
```

联调工作台使用步骤：选择「从站模式 (TCP Server)」或「主站模式 (TCP Client)」→ 填端口/地址及链路参数（k、w、t1/t2/t3、CoT/CA/IOA）→ 点击「启动监听 / 连接」→ 用 U 帧按钮、快捷构造 I 帧或原始帧发送，日志区实时显示收发报文与中文解析结果。

## 版本历史

| 版本 | 内容 |
|------|------|
| V4.0 | 补齐 20 个 TI 的报文编码；新增 Netty 链路控制状态机（序号、k/w 窗口、t1/t2/t3、发送队列）；新增 CoT/CA/IOA 字段长度可配置；新增 Swing 图形联调工具 iec104-gui |
| V2.1 | 完成104格式报文组装 |
| V2.0 | 完成101规约报文组装，修复101解析bug |
| V1.0 | 完成101和104规约的解析 |

## 联系

E-mail: mr.zhangyu.me@qq.com
