# 真实 Core 协作试验 · 志愿厨房

[可运行单文件](../examples/rota/rota.html) · [手机宽度截图](live/phone.png) · [工作台修订 2](live/desk22.png)

**结论**　Android Core 确实创建了独立子线程，子线程有独立请求和工具回执。模型在两次初始请求中均未主动委派，需要测试者补充要求。网页通过独立验收的版本含 Mac 侧修复。不能据此声称无人干预交付或优于其他团队。

## 入口和边界

独立 Android 15 ARM64 模拟器，Vivy 原版 634 顺序安装两位伙伴与松本。首轮松本为 0.2.1，复测换成 0.2.2，[回读 330 项](live/readback.txt)。两次本地构建号均为 637。Mac 使用已有连接，先发合成就绪探测。临时本机 HTTPS 转发通过证书指纹限定连接。仅绑定回环，Android 只获得临时凭据。请求送到配置提供者的 Chat Completions 端点，模型 kimi-k2.6，thinking disabled。转发 messages 和 tools，限制输出 3600 token。无脚本选工具，无伪造模型返回。仅用临时空白工程和合成姓名，未绑定个人设备、真实人员名单或用户会话。真实 CLI 授权、模型费用和连接由环境提供，未在仓库分发代理或密钥。

## 第一次 · 完整产物

1. [初始意图](live/intent.txt)在[普通聊天](live/start.png)一次提交，不给岗位安排。模型发现 Skill 并在设备检出写入 10,249 字节的 [V1 文本](../tests/fixtures/first.html.txt)。可选问题未阻塞，也没有观察到模型主动发送偏好问卷。设备缺少 Node，另写的试算不能代表网页实测。
2. 第 10 次请求附近，测试者[追加一次独立复核要求](live/steered.png)。第一次 spawn 对应的会话提示[连接提前关闭](live/coreSpawn.png)。[点一次恢复](live/coreResume.png)后第 12 次请求派出 review_rota，第 13 次等待。仅一位复核者有读回与完成证据。第 14、15 次为子线程，cat 回读与首版一字节不差。指出 UTC 跨日风险，遗漏新增不可用日仍保留旧班次，误读了两位全勤人员的约束。
3. 父线程两次补丁失败，分别为格式、定位不匹配。第 19 次改用整文件写回，20 次读取 [V2 文本](../tests/fixtures/reviewed.html.txt)，10,400 字节。两次 report 误用修订 1 被拒，改为 0 后 result 超出 160 字，旧版只报 unavailable。26 次计量请求后触及测试上限，未完成手机交付确认。0.2.2 增加具体字段错误、长度、重新读取与独立验收指引。未放宽授权或自动接受错误输入。
4. 独立复核先定义测试，再检查产物。每人每天最多一班，能排尽排，在此前提下最小化班次数平方和。该评估只覆盖单周，不评价跨周公平。Bea 和 Cam 每天都能来，Ana 仅周一、二。UTC 初版给出 4/3/0，平方和 25，最优 3/2/2 为 17。V2 消除了本例时区差异，却保留不公平分配和修改后的冲突。

| 320 px 离线 Chrome | [V1](live/first.txt) | [V2](live/reviewed.txt) | [Mac 修复](live/final.txt) |
|---|---:|---:|---:|
| 页面宽度 | 369 | 369 | 320 |
| 修改不可用日期后仍保留旧班次的时区数 | 3/3 | 3/3 | 0/3 |
| 三个时区的结果一致 | 否 | 是 | 是 |
| UTC 平方和 | 25 | 25 | 17 |

Mac 团队对 V1 改用七天位掩码动态规划，本地日历和跨周失效，修复窄屏并去掉需求外的未验证导入。独立浏览器复核通过空缺、重载、夏令时、跨年、40 字姓名和拒绝存储测试。发现键盘焦点缺口，改用原生按钮并增加 Enter 与 Space 回归。只在本机浏览器验收，未经真实手机触摸验证。

## 第二次 · 核对纠错

[单独任务](live/intent22.txt)重放同一反例，明确目标函数。首答[错误地把 3/3/1 说成 17](live/reply22.png)，实际为 19。[首份报告](live/first-report.json)证明成功存储不代表结论可信。测试者[明确要求独立复核](live/second22.png)，Core 派出 rota_arithmetic。子线程尝试 Python 未成功，随后用设备 bc [枚举分配](live/arithmetic.txt)。父线程等待、inspect、重新 report。[聊天](live/end22.png)与[第二份报告](live/corrected-report.json)回读正确。独立穷举也得 17。三个选项只是结论摘要，未达到可比较的三种产品方案要求。

## 调用成本

| 试验 | 计量请求 | 输入 | 已缓存 | 输出 | 子线程输入 / 输出 |
|---|---:|---:|---:|---:|---:|
| [产物](live/usage.json) | 26 | 590429 | 522752 | 12821 | 20351 / 420 |
| [决策](live/usage22.json) | 14 | 168282 | 131840 | 2119 | 37014 / 1083 |

[脱敏委派与工具回执](live/roles.json)将 spawn 和 wait 的调用别名关联到返回的任务名、命令输出摘要。子线程分别为 14–15 和 8–11。归属依据是等待区间内另起的工具上下文和连续工具调用 ID，提供者未返回独立的线程账单。协调工具请求分别为 3 和 2 次，第一轮含一次未确认的 spawn。每轮各有一次人工纠偏，另需一次恢复。两轮请求累计响应耗时分别为 242.23 和 50.60 秒，重叠时间不能按墙钟相加。未包含 Mac 研发、其他团队、网络失败重试和就绪探测的 88 token。没有计费账单，不能给出金额。两次任务范围不同，不能直接比较性价比。

## 重放

在 Node 环境指定 PLAYWRIGHT_CORE 为 playwright-core 路径，CHROME 为 Chrome 可执行文件。旧版测试夹具仅供离线重放，不导入外来文件。真实模型可在隔离设备从相同文本重新发起，输出并不确定。

```sh
node tests/rota_oracle.mjs
node tests/rota.mjs tests/fixtures/first.html.txt --baseline
node tests/rota.mjs tests/fixtures/reviewed.html.txt --baseline
node tests/rota.mjs
python3 tools/run_metrics.py evidence/live/usage.json
python3 tools/run_metrics.py evidence/live/usage22.json
```
