# Matsumoto 松本 · 0.2.2

[侧栏实测](evidence/room.md) · [真实 Core 试验](evidence/live.md) · [私有 Git 子模块接入](integration/README.md) · [离线志愿排班成品](examples/rota/rota.html)

在 Vivy 应用中查看工程成果、比较三个方向、给出反馈。星空观测站协助检查交互负担，潮汐灯塔核对交付文件指纹。用户无需分派岗位。

[手机架构图](docs/architecture.html) · [静态预览](evidence/architecture.png) · [Android 实测](evidence/android.md) · [心种](docs/heartseed.md) · [离线出行清单](examples/fieldkit/index.html)

<img src="evidence/android/pngRooms.png" width="260" alt="松本首页"> <img src="evidence/android/result.png" width="260" alt="工作台"> <img src="evidence/android/pngSeed.png" width="260" alt="心种">

## 导入到 Vivy

侧栏长期协作入口需要经主程接入子模块。下列 Creator 包可从应用列表使用。本版面向原版 634，按 634.1 图标规范打包。[632 验证版](https://github.com/a1623040547-source/vivy-matsumoto/tree/d55c675/dist)保留旧图标契约。三个原生 Skill 各自有清单，使用同一套 Creator，无需其他安装器。当前版本每次只接受一个清单。按下列顺序在 Vivy 根目录空闲执行会话，使用技能空间 → Skill Creator → 已安装技能与来源 → 手动审查来源 → 选择文件，核对仓库与摘要后再构建更新。安装每个包可能需要系统确认。避免在已有同名试验包的工程上重复导入，当前不提供自动覆盖。

1. [潮汐灯塔](dist/matsu_proof.patch.txt)
2. [星空观测站](dist/matsu_lens.patch.txt)
3. [松本](dist/matsumoto.patch.txt)

在侧栏 **应用 → 松本 → 项目工作台** 打开，选择方向可跳过。点带入聊天草稿，补充目标并确认发送。当前工程须具备对应 Skill 绑定和可用模型连接。Core 决定可用工具及是否支持多 Agent。回报是 Agent 提交的证据摘要，需核对实际交付物。工程成员版本和文件摘要见 [验收输出](evidence/live/readback.txt)。

偏好学习在工程内默认关闭。三种方向固定为简明、周全、省时，明确选择优先。只把本轮选择、反馈和授权后的倾向摘要提供给工程 Agent。开启小时跟进需另行发送请求并满足 Core 连接条件。它可能消耗模型额度。撤回后记得在会话定时任务内核实删除，页面上次登记编号不证明仍在运行。

## 验证与开发

使用 Vivy c4acc0d 的隔离副本、Git、Python 3.9+、JDK、org.json 20240303、Node 以及 Chrome 与 playwright-core。VIVY 指向宿主，APK 指向原版 634。已装源码来自隔离设备的 assets/source.json。浏览器测试只用临时配置和合成数据。

```sh
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 tests/readback.py "$APK" "$INSTALLED_JSON"
python3 -m unittest discover -s tests
node tests/fieldkit.mjs
node tests/ordering.mjs
```

Android 验收说明另列 JVM 和协议测试。三个包均以原始 192 px 透明 PNG 和 nearest 采样交给宿主。artwork 保留 48、96、192 三种尺寸，心种为页面内附图。未嵌入其他图标解码器。自绘图形和生成器随工程提供，未分发宿主、字体、浏览器或外部运行库。沿用 [Vivy 许可](LICENSE)。

## 历史实验 · 0.1 邀请卡

安装 Python 3.9 或更新版后双击 **Matsumoto.command**，或在仓库运行 `python3 matsumoto.py --open --port 0`。关闭服务用 Ctrl+C。数据保存在本机 local.sqlite，默认不启用个人模型。仅供可信的单用户环境。前端没有外部网络依赖。

1. 点「我的偏好」开启跨项目记录，选 B。新建另一主题，检查是否首先展示几何海报。
2. 改选 C，在偏好中看预测与实际是否相符。可撤回、删除单项、关闭或清空。笔记只供本人查看，不参与决策。
3. 换版、暂停或重启服务，检查制作记录、验证结果与下载。标题上限 100 字，版面为估算，实际字形依赖设备字体。

[架构与专业依据](docs/architecture.md) · [行为验收](docs/behavior.md) · [独立浏览器证据](evidence/review.md) · [对照实验与限制](evidence/results.md)
