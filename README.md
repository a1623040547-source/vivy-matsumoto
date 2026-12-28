# Matsumoto（松本） · 0.1

输入一个活动主题，拿到三张可以下载的邀请卡。只想看结果可以直接下载，点「不好，再改改」会保留主题换一版。选择、跳过和开启跨项目偏好彼此独立。

![邀请卡工作室](evidence/home.png)

[原创熊形图标 · 深浅背景与三种尺寸](evidence/icon.png)

## 在 Mac 体验

安装 Python 3.9 或更新版后双击 **Matsumoto.command**，或在仓库运行 `python3 matsumoto.py --open --port 0`。关闭服务用 Ctrl+C。数据保存在本机 local.sqlite，默认不启用个人模型。仅供可信的单用户环境。前端没有外部网络依赖。

1. 点「我的偏好」开启跨项目记录，选 B。新建另一主题，检查是否首先展示几何海报。
2. 改选 C，在偏好中看预测与实际是否相符。可撤回、删除单项、关闭或清空。笔记只供本人查看，不参与决策。
3. 换版、暂停或重启服务，检查制作记录、验证结果与下载。标题上限 100 字，版面为估算，实际字形依赖设备字体。

[架构与专业依据](docs/architecture.md) · [行为验收](docs/behavior.md) · [独立浏览器证据](evidence/review.md) · [对照实验与限制](evidence/results.md)

## 在 Vivy 引入

用 Creator 审查 [独立补丁](dist/matsumoto.patch.txt)，核对 matsumoto 0.1.0 和 SHA-256，安装并在目标工作区启用，下一轮用 core_info 查看实际目录。通过 skill_call 读取工作契约或提取交接项。

```json
{"namespace":"matsumoto","action":"resource","args":{"name":"workflow"}}
```
```json
{"namespace":"matsumoto","action":"run","args":{"name":"next_step","args":{"checkpoint":"{\"next\":\"复验导出\"}"}}}
```

此包为数据型 Skill，提供流程与只读工具。交互界面、SQLite、个人模型和本地渲染在 Mac 原型中运行，手机导入不会启动这些组件或创建定时任务。当前没有手机实装、真实模型后台编排或长期用户研究结论。

## 验证

```sh
python3 -m unittest discover -s tests -v
python3 -B tools/experiment.py ../dev-team
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 "$VIVY/bench/skill_discovery.py" "$JSON_JAR" "$APK" dist/matsumoto.patch.txt
node tests/recovery.cjs
```

VIVY 指向隔离宿主检出，JSON_JAR 使用 org.json 20240303，APK 使用已发布的 632，需 Git 与 JDK 17+。浏览器测试先按[复核说明](evidence/review.md)配置 Chrome 和 playwright-core，务必使用临时库。实验调用相邻团队工程的临时测试夹具。运行产品仅依赖标准库与系统浏览器。SVG 为程序生成，未嵌入第三方字体。上游、团队夹具与浏览器工具均不分发。仓库沿用 [Vivy 许可](LICENSE)。
