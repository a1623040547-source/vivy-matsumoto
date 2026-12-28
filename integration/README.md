# 私有组合构建 · Android

主程交接基线为 Vivy c4acc0d。[唯一宿主补丁](host.patch)含通用 SideRoom、RoomPort、侧栏发现与真实 gitlink。没有修改用户的主工作树，也没有在公开远端发布提交。Vivy 主程负责宿主合并、版本号和发布。松本团队维护私有模块，交付已核对的提交与证据。宿主发布负责人尚待主组确认。

## 仓库边界

- 宿主只枚举拥有应用入口且实现 SideRoom 的原生模块。RoomPort 将用户主动发送的文字交给现有 Core，检查当前屏幕、会话、工作目录、忙状态、附件、草稿和连接。核对任务编号、会话、输入序号与内容，只取相邻公开答复。未完成时可选择结束等待，不自动重发。遇到状态变化不替用户重发。角色、调查、语音、卡片、反馈和本地数据均在松本侧。
- 松本会话按工程与当前 Vivy 线程隔离。单独保存最近 32 个本页回合，每条回复显示最多 4000 字。清除本页保留 Core 会话与项目成果。不是全局独立的跨线程账号。复用当前会话意味着此前的 Core 上下文仍可能参与推理。表达预览仅改变本机阅读方式，项目报告单独标注为共享。用户反馈独立于发送，明确选择仍由工作台授权设置决定是否计入统计。心种不包含聊天全文。奖励只在用户点击认可后出现。
- Git 子模块固定在 external/matsumoto，update = none 让未授权用户正常克隆。默认宿主源码扫描只读 android 与 application 等显式路径。私有构建从干净的临时克隆内执行一次 stage.py，按 gitlink 核对工作副本，限于三包代码、素材与私有页面，并在临时工作副本的 .skill/skills.json 绑定精确版本。已有禁用或冲突版本会拒绝，其他引用保留。禁止把装配结果提交宿主，禁止复用私有工作副本构建公开发行版。APK 内含源码，不得上传公开 Release、CI 公共缓存或测试日志。
- 公开构建不带松本入口。允许私有源码的环境才显式检出。若需要公众也直接使用松本，需要另行确定可分发的源码授权或可独立加载的已签名模块机制。私有仓库不随 gitlink 公开，仓库路径与提交号会随宿主补丁可见。现有 Creator 包保留原生应用入口，单独导入不增加宿主侧栏。

## 主程复现

在干净隔离的 Vivy c4acc0d 克隆执行。先审查补丁，按主工程贡献规范在隔离分支提交 gitlink。以下固定的是代码提交，后续 dev 的证据补充无需重定向。

```sh
git apply --index "$MATSUMOTO/integration/host.patch"
git commit -m 'Discover optional native rooms and pin private module'
git ls-tree HEAD external/matsumoto
git submodule update --init --checkout -- external/matsumoto
test "$(git -C external/matsumoto rev-parse HEAD)" = 10b0cce91d8ebc40f4ef2c57cf391b43e9c92347
python3 external/matsumoto/integration/stage.py --private-staging
gradle --offline --max-workers=1 assembleRelease
```

使用宿主 BUILDING.md 规定的 JDK、SDK、编译器和原生 Core 输入。非授权克隆跳过子模块检出与装配两步，在另一个干净目录单独构建。构建时禁止将凭据写入 .gitmodules、Gradle 参数、源码或 APK。回读使用 tests/verify_room.py，第三个可选参数为同一宿主未挂载时的 assets/source.json。任何接入版本变化都需重新复验。
