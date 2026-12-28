# 松本 0.2 · Android 验收

## 0.2.1 · PNG 图标

独立测试机重新安装团队发布件 634。核对主组 c4acc0d 的 ARCHITECTURE.md 和 634.1 清单，使用同目录 icon.png、nearest 采样和标准 Git binary literal。依次从 Creator 选择[潮汐灯塔](android/pngshow.png)、[星空观测站](android/pngLens.png)、[松本](android/pngRoot.png)。三个包均经发现、重复安装拒绝、清单不兼容拒绝、来源篡改拒绝测试。仅声明的图标作为 PNG 进入包，心种文件标识继续使用普通页面附图。无独立图片加载器。

[逐次 APK 回读和测试](png-checks.txt)使用 tests/readback.py，首个参数为原版 634 APK，第二个为本地构建的 APK，第三个为累积安装包数。对比 assets/source.json 中所有源文件和图标，只有工程绑定文件按 JSON 语义比较。635 至 637 是本地更新号。独立复核与聊天、心种操作证据对应之前的 0.2.0。新版测试脚本已统一两次调用中的三条方案文字，未把旧协议记录算作新回放。

[最终安装](android/pngInstalled.png)回读 330 项与一份绑定。[应用列表](android/pngApps.png)仅松本一个入口。[首页](android/pngRooms.png)可打开[星空](android/pngSky.png)与[灯塔](android/pngTide.png)。全新安装后经系统文件选择器选取 0.2.0 留下的 70 字节明文心种，核对[替换提示](android/pngConfirm.png)，[恢复成功](android/pngRecovered.png)后[工作台选中 C](android/pngChoice.png)。同一模拟器跨版本，尚未跨物理设备或在 Android 端实测加密文件。

## 0.2.0 隔离与入口 · [d55c675](https://github.com/a1623040547-source/vivy-matsumoto/tree/d55c675)

采用独立的 MatsumotoQA Android 15 ARM64 模拟器、独立 Vivy 26d1949 检出及团队发布的 632 APK。空账号，合成数据，禁用外部工程写入。Creator 逐个核对来源、信任选择与构建，按系统提示在测试机确认 Vivy 更新权限。633、634、635 是本机逐次更新的构建号，不是正式发布版。

- [潮汐灯塔](android/proofInstalled.png)、[星空观测站](android/lensInstalled.png)、[松本](android/rootInstalled.png)构建成功。首次试作曾被宿主工程隔离检查拒绝。改为 SkillSpace.target 和既有 Worker 权限后重新构建。
- [应用列表](android/applications.png)仅一个松本入口。[首页](android/rooms.png)里能打开[工作台](android/desk.png)、[观测站](android/sky.png)和[灯塔](proof-room.png)。伙伴可独立安装。完整组合需先安装两位伙伴，不能在缺成员时装根包。
- [记录同意与选择](android/preference.png)从初始关闭开始。选择 C 后计入 1 票。[保存心种](android/saved.png)由 Android 选择下载目录，70 字节明文文件写后回读一致。[确认替换](android/restore.png)显示一票且提示来源未验证，[恢复](android/restored.png)后学习关闭，强停重启[选项仍为 C](android/after.png)。桌面 JVM 验证加密、损坏、过期、重复和错误口令。手机端未将口令送入聊天。
- 原创像素熊与心种见[伙伴图](companions.png)。检查深浅底和缩放，不使用原作素材。632 宿主只认 SVG 清单。PNG 适配见 0.2.1。

## 真实工程与对照

[随身包](../examples/fieldkit/index.html)由独立制作角色实现，另一角色从浏览器入口验收并复验修复。详见[独立记录](fieldkit.md)。完全离线，刷新后保留勾选，筛选时导出依旧包含 11 行数据。首次发现名称纠正后错误未清除，修正再跑。

[三种排序](ordering.json)复现同一个具体目标。360 × 740 视口中只剩充电器和数据线未装，刷新后再找到它并完成。按用途排第九，滚动 400 像素两次。轻量优先排第七，滚动一次。遗漏优先排第一，无需滚动。三种均可完成，手工勾选均为一次。任务特意选取末项，不可外推到所有出行场景。排序试验本身没有模型调用，未计开发模型费用。制作和复核来自本轮研发分工，未由手机端自主派发。没有付费团队基线，不主张优于现有团队。

## 可复验边界

- 读回已装 APK 的 assets/source.json。官方 SkillReleaseCheck 带 installed 参数时以字符串比较 .skill/skills.json，Android 与桌面 org.json 的键序不同。另用 tests/readback.py 只把该文件按 JSON 映射比较，其余文件按字节文本核对原版加三个包，不跳过差异。
- Worker 在当前作用域查找工具，实际写操作必须经过宿主。联调使用 tests/android_probe.py 的一次性本机 TLS 回环，模拟器地址 10.0.2.2、端口 39749，测试证书固定摘要，Iris 名称与虚构口令。它是确定性协议夹具，只用于新建空白模拟器。连接用户设备或真实账号前应停用，不作为生产服务。
- 初次聊天试验发现 Worker 会把布尔字段序列化为文字。观测站旧版按布尔对象读取导致 invalid，已改为 getBoolean 并增加 Worker 反例测试。
- 来源与程序边界见 [心种 V1](../docs/heartseed.md)。只有应用运行时检查本地信号。工作台打开期间约每分钟复查，另可用 Core 定时回合调用 refresh。非持续系统采集。设备系统权限、模型连接与费用条件仍由宿主控制。
- 暂无可用的独立测试模型连接。默认 CLI 和备选模型请求均未获得可用答复。不能把协议测试计作真实多 Agent、自主长期工作或用户满意度证据。

```sh
javac --release 8 -cp "$JSON_JAR" -d .lab/jvm application/skills/matsumoto/native/{Heartseed,MatsuModel}.java tests/{HeartseedTest,MatsuModelTest}.java
java -cp ".lab/jvm:$JSON_JAR" app.vivy.android.HeartseedTest
java -cp ".lab/jvm:$JSON_JAR" app.vivy.android.MatsuModelTest
python3 "$VIVY/bench/skill_discovery.py" "$JSON_JAR" "$BASE_WITH_MEMBERS" dist/matsumoto.patch.txt
python3 tests/readback.py "$ORIGINAL_APK" "$INSTALLED_JSON"
```

## 632 协议回放

独立测试机卸载重装后选回此前导出的[心种](android/seedReload.png)，确认替换后从[工作台草稿](android/finalDraft.png)发送。[会话](android/finalChat.png)的 refresh 返回 C 和修订 1，两个伙伴分别[比较](android/skyAfter.png)和[提取摘要](android/proofAfter.png)，report 后回读修订 2。[结果](android/result.png)可选[修改](android/revise.png)。[小时草稿](android/hourlyDraft.png)经发送、[登记](android/scheduled.png)、回读 armed 和删除，测试结束时任务列表为空。界面的上次编号是历史记录。未等待自然触发。

[协议明细](android/protocol.txt)与[独立复核](independent-android.md)分别记录范围。摘要属于松本清单，未绑定随身包。比较与报告的 A 文案不同，不能据此判断同一实验胜负。
