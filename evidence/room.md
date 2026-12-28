# Sidebar checks

[Integration](../integration/README.md) · [Original gitlink](room/gitlink.txt) · [Core task](live.md)

The original experiment used an isolated host at c4acc0d and a private checkout under external/matsumoto. Its staging patch and script are reproducible at e609cee. The integrated host now uses modules/matsumoto.

- [Inventory](room/inventory.txt) compared 314 unchanged host entries with 20 additional module files. The emulator retained synthetic chats across an update. The [sidebar](room/sidebar.png) opened the [room](room/roomEntry.png) directly. Closing a test connection and cancelling left a [stale wait](room/cancelled.png).
- [End the wait](room/recover639.png) recovered the [draft](room/kept639.png). Only an explicit [send](room/send639.png) retried. The [provider trace](room/usage639.json) includes two rejected calls. The model replied but [tool discovery failed](room/blocked639.png). That staging build had omitted root Skill bindings.
- [Brief](room/open639.png), [detailed](room/detail639.png) and [selected](room/selected639.png) views checked local reading choices. Android TTS connected but no suitable offline voice was verified. The [retry state](room/tts639.png) is not evidence of playback.
- The staging regression checks preserve unrelated bindings, reject incompatible or denied pins, and refuse repeated assembly. A later build must separately verify live tool use.

## 640 真实交接与冷启动

[成品清单](room/final-inventory.txt)确认三个版本引用、20 个模块文件与 314 个公共种子文件。私有 APK 137105496 字节。清单中的公开 APK 仅用于验证不含私有文件，314 项对照来自同版未挂载种子。

1. 从[侧栏](room/side640.png)进入现有合成排班聊天。模拟器初次启动有其他应用无响应及恢复提示。随后 [Core 未能启动](room/send640.png)，输入留在页面上，模型端没有请求。强停重开后手工重输一次，未证实未发送草稿跨进程保存或首次启动故障根因。
2. [发送](room/check640.png)后 Kimi K2.6 通过 core_info 发现模块，[工具结果摘要](room/tools640.json)显示 inspect 成功读取第 2 轮版本 3，report 成功写入第 3 轮版本 4。[答复](room/answer640.png)与[成果卡](room/round640.png)确认周一由 Ana 值班。此次仅交接已有结论，未重做排班或触发新的子 Agent。
3. 测试员点[认可](room/accepted640.png)。强停后重新从相同聊天的侧栏进入，[冷启动回读](room/restored640.png)仍有交接答复、认可标记及之前的 B 阅读方式。测试服务已停止，未发起第二次模型交接。没有将测试操作当作真实用户偏好。
4. [计量](room/usage640.json)可用 python3 tools/run_metrics.py evidence/room/usage640.json 重算。4 次请求共输入 75301，缓存命中 55552，输出 299，模型请求耗时合计 13.56 秒，不含前端等待，未获得账单。建议下一轮优先减少交接时重复传递的上下文，并在不同模型上复核自主分工。

本轮通过的是专用页面在同一工程、同一聊天中的真实工具往返与已完成结果恢复。尚未验证执行中断后的自动续跑、跨线程长期任务或正式宿主发行。长对话需滚动才能看到新成果。建议在宿主就绪检查失败时给出具体恢复入口。
