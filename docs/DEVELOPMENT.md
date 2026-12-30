# yuZh 开发指南

yuZh 是一个使用 Java 17 和 Maven 的 IntelliJ Platform 插件。插件 ID 为 `com.yuyu.yuzh`，编译基线是 IDEA Community 2024.1，对应 build 241。首次构建会下载 IDEA SDK。

## 本地构建

```bash
mvn clean package
```

安装包生成在 `target/yuZh-<version>.jar`。构建会把 IDEA SDK 解包到 `target/idea`，用 Ant 的 `javac` 加载 IDE 类库，再用 Maven Shade 把 Hutool 和 jsoup 打进安装包。SDK 与依赖已缓存时，可以用 `mvn -o clean package` 离线构建。

开发时可以在 IDEA 中配置 IntelliJ Platform Plugin SDK 和 **Plugin** 沙箱运行配置。验证最终产物时，在 **Settings → Plugins → ⚙ → Install Plugin from Disk…** 中安装生成的 JAR。

## 代码结构

| 位置 | 职责 |
| --- | --- |
| `src/main/resources/META-INF/plugin.xml` | 插件介绍、兼容范围、工具窗口、设置页和动作注册 |
| `ui/YuZhPanel.java` | 推荐列表、预取、评论、书签和右键操作 |
| `ui/StyledContent.java` | 使用 Swing `StyledDocument` 渲染正文和评论 |
| `actions/` | 在当前项目中开关工具窗口，以及在面板内翻阅和切换评论 |
| `service/ZhihuFeedService.java` | 请求知乎推荐和评论接口，处理节流、重试及内容解析 |
| `service/MarkdownExport.java` | 生成正文或评论的 Markdown |
| `model/`、`settings/` | 阅读数据模型、设置页和本地持久化 |

Java 源码位于 `src/main/java/com/yuyu/yuzh/`。网络请求在后台执行，界面更新回到 Swing 事件分派线程。知乎网页接口可能改动，本地打包通过后还需要实测推荐和评论。

## 快捷键验证

安装 JAR 并打开一个项目后：

1. 在编辑器里按 **Alt + W**。确认首次可打开并聚焦 yuZh，再按一次会收起。
2. 打开 yuZh 后点击编辑器，再按 **Alt + W**，确认能从编辑器收起当前项目的工具窗口。
3. 在 yuZh 内验证 **A**、**D** 和 **S**。切回编辑器后确认这些字母仍可正常输入。
4. 在 **Settings → Keymap** 中搜索 `yuZh`，确认窗口开关可以改绑。动作沿用 `yuZh.HideToolWindow` ID，以保留已有的自定义键位。

## 发版

1. 同步更新 `pom.xml` 的版本、README 的安装包名称和 `plugin.xml` 中的版本说明。
2. 执行 `mvn clean package`，确认 JAR 包含 `META-INF/plugin.xml` 和三个 SVG 图标。
3. 安装 JAR，验证窗口开关、翻阅、评论和 Markdown 导出，再创建对应的 Git tag。
