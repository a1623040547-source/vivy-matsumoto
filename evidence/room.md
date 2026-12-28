# 松本 · 独立侧栏验收

**隔离版，未发布到 Vivy。** [接入说明与补丁](../integration/README.md) · [子模块固定版本](room/gitlink.txt) · [真实多 Agent 试验](live.md)

## 工程与权限

在 Mac 临时克隆 Vivy c4acc0d，宿主只提供通用入口和会话桥。松本的独立私有仓库固定在 external/matsumoto。使用本地 Git 克隆源完成 gitlink 验证，.gitmodules 指向不含凭据的 HTTPS 仓库，update 为 none。用 git clone --recurse-submodules 重新克隆，默认跳过私有检出。重放 integration/host.patch 后写出的 Git 树与候选一致。没有改动主 Vivy 工作树、改变仓库可见性或上传 APK。

- 无私有模块的初版通用桥接 APK 通过 assembleRelease，回读无松本文件。初版使用空列表，之后改为从注册模块发现入口。最终无子模块检出执行 packSeed，不把早期 APK 说成最终版发布验证。
- 本机版本 638 通过宿主校验及构建。对照同一桥接版本无子模块的种子，314 项原样保留，新增 20 项与松本私有模块一致。[初次回读](room/inventory.txt)。
- 在空白模拟器从 637 更新到 638，保留合成测试会话。侧栏显示[松本入口](room/sidebar.png)，点击进入[独立页面](room/roomEntry.png)。旧的项目报告出现，点发消息后[同一任务可在普通聊天看到](room/offlineChat.png)。故意关闭测试连接并取消，复现[仍在等待](room/cancelled.png)。修订版将发送记录与任务 ID 绑定，增加单条结束等待，不自动重发，维持原记录。试读偏好与项目投票分开。
- 639 回读 314 项和 20 个私有文件。重新进入松本可[结束等待](room/recover639.png)，[原文回到输入框](room/kept639.png)，再次[点按发送](room/send639.png)才调用 Core。真实模型通过原来的合成聊天回答，但[工具发现失败](room/blocked639.png)。[六个计量请求](room/usage639.json)包含两次被拒的工具调用。不算成功使用松本。Creator 路径在工程根生成版本引用，最初的私有装配遗漏了这一步。
- 639 还验证了[认可与简明表达](room/open639.png)、[详细表达](room/detail639.png)、[选择 B](room/selected639.png)。A/B/C 切换只改预览，选择写入本地阅读方式，未把试读当成方案投票。Android 已连接系统 TTS，但没有通过离线声音检查，[提示重试](room/tts639.png)。没有验证发声。卡片可交互的范围是对当前结果的阅读方式演示，暂不能直接打开 Agent 写出的任意工程，也未提供媒体文件下载或播放。
- 640 对照 Creator 行为修订工程绑定。对成品做负例验证，现有明确拒绝和冲突版本都在复制前停止。tests/test_stage.py 使用真实本地 gitlink 验证相同规则、保留其他引用和拒绝重复装配。宿主桥接文件与 639 相同，只有子模块指针更新。
