# yuZh

在 IntelliJ IDEA 的右侧工具窗口里读知乎。编译或跑测试的间隙，可以翻几条推荐、看看评论，按 **Alt + W** 随时打开或收起。

## 安装与开始阅读

1. 在 IDEA 中打开 **Settings → Plugins → ⚙ → Install Plugin from Disk…**，选择 `yuZh-1.7.1.jar`，按提示重启。
2. 在浏览器登录知乎，打开开发者工具的 **Application → Cookies → https://www.zhihu.com**，复制 `z_c0` 的值，写成 `z_c0=你的值`。也可以在 **Network** 中选中一条发往知乎的请求，复制完整的 `Cookie` 请求头的值。
3. 在 IDEA 的 **Settings → Tools → yuZh** 中粘贴 Cookie，点 **Apply**。
4. 按 **Alt + W** 打开 yuZh，再按 **D** 拉取推荐内容。

从 zine 或 zhFish 升级时，请先卸载旧插件，然后重新填写 Cookie 并设置自定义键位。yuZh 从 1.7.0 起使用插件 ID `com.yuyu.yuzh`。

## 快捷键

| 操作 | 默认键位 | 生效范围 |
| --- | --- | --- |
| 打开或收起工具窗口 | **Alt + W** | 当前 IDEA 项目窗口，包括编辑器 |
| 上一条 | **A** 或 **↑** | yuZh 工具窗口内 |
| 下一条 | **D** 或 **↓** | yuZh 工具窗口内 |
| 在正文和评论之间切换 | **S** 或 **C** | yuZh 工具窗口内 |

在 **Settings → Keymap** 中搜索 `yuZh` 可以改绑或解绑。升级后如果动作仍显示自定义的旧键位，可以重置该动作以使用新默认值。

## 阅读与导出

- **正文**支持调整字号和行距，颜色随 IDE 主题切换。重新打开插件时，可以接着读上次的内容。
- **评论**支持按时间或热度排序。点「更多评论」继续加载。
- **右键菜单**可以复制选中内容、复制纯文本或 Markdown、导出 `.md` 文件，也可以在浏览器中打开原文。

推荐或评论加载失败时，可以检查 Cookie 是否过期。评论暂时无法加载时，也可以通过右键菜单打开原文。

## 隐私

Cookie 和阅读位置保存在 IDE 本地配置的 `options/yuZh.xml`。插件直接向知乎发送读取请求。

## 项目信息

- 作者 yuyu。使用 [Apache License 2.0](LICENSE)。
- 问题和建议可提交到 [GitHub Issues](https://github.com/973345xl/yuZh/issues)。
- 构建、调试和发版流程见 [开发指南](docs/DEVELOPMENT.md)。
