# 随身包独立验收

用全新 Chrome 159 临时配置，不启动服务，断网后打开 [本地单页](../examples/fieldkit/index.html)。所有操作通过浏览器界面执行。只有最后一项故障检查在测试页模拟存储被拒。实际文件哈希、检查及下载摘要见 [fieldkit.json](fieldkit.json)。

- [初始页面](fieldkit-desktop.png)有九件预置物品。添加带重量和未称重的合成物品，勾选、删除并分别撤销，剩余数与实际行数一致。刷新、关闭页面并在同一浏览器配置重新打开，勾选、排序与筛选保留。删除全部并刷新不恢复预置条目，仍可重新添加。
- 按用途分组、轻量优先递增且未知重量置尾、遗漏优先把已装物品移到最后。只看剩余时下载实际文本，逐行比对顺序、名称、标记和数量。导出保留隐藏的已装项目，共 11 件，其中 10 件未装。UTF-8 开头带 BOM，组合表情 👩‍🎨 保留。
- 对 320、360、390、768 像素宽度检查水平溢出。人工复看 [320 像素页面](fieldkit-narrow.png)和[添加表单](fieldkit-entry.png)，按钮、进度与输入框可辨认。首轮发现更正名称后仍提示空名称。修复后重跑，提示及时清除，负重量无法提交，取消不增加物品。
- 断网状态下页面未发起外部请求，未捕获脚本异常。模拟拒绝本地存储后页面提示无法保存，仍能导出新加项目。未覆盖移动端文件管理器、真实触控与软键盘、浏览器重启、跨设备同步或换文件路径后的恢复。

## 复现

在工程根目录运行。使用本机可信的 Chrome 和 playwright-core，测试时未读写日常浏览器配置。

```sh
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
PLAYWRIGHT_CORE=/opt/homebrew/lib/node_modules/openclaw/node_modules/playwright-core \
node tests/fieldkit.mjs
```
