# yuZh 开发者文档

面向维护者：构建方式、代码结构、实现细节与发版流程。使用者请先看 [README](../README.md)。

- 仓库：<https://github.com/973345xl/yuZh>
- 插件 ID：`com.yuyu.yuzh`（发布后不可更改）
- 技术栈：Java 17、IntelliJ Platform 2024.1+、Maven

---

## 环境要求

| 项 | 版本 |
|---|---|
| JDK | 17（`maven.compiler.release=17`） |
| Maven | 3.6+ |
| IntelliJ IDEA | 2024.1 及以上（`since-build="241"`，未设上限） |

## 构建

```bash
mvn clean package
# 产物：target/yuZh-<version>.jar
```

首次构建会从 JetBrains 仓库下载 `ideaIC` 2024.1（约 600 MB，仅一次），之后走 `~/.m2` 缓存。

### 为什么用这套非标准流水线

IntelliJ 平台官方只提供 Gradle 插件，Maven 侧没有能自动挂载 IDE SDK classpath 的官方插件。本工程的五步流水线：

1. `maven-dependency-plugin` 解压 `ideaIC`（`type=zip`、`scope=provided`）到 `target/idea`
2. `maven-dependency-plugin` 把运行期依赖（hutool-http / hutool-json / hutool-core / jsoup）复制到 `target/deps`
3. `maven-antrun-plugin` 以 `target/idea/lib/*.jar` + `target/deps/*.jar` 为 classpath 直接调用 `<javac>` 编译
4. `maven-compiler-plugin` 用 `<skipMain>true</skipMain>` 让位，避免重复编译报错
5. `maven-shade-plugin` 打出包含依赖的 fat jar，`META-INF/plugin.xml` 与图标一并进包

改 `pom.xml` 里的 `<intellij.version>` 会同时改变编译所用 API 与目标平台下限，务必同步调整 `plugin.xml` 的 `since-build`。

### 公司代理下的 TLS 问题

`PKIX path building failed` 时追加：

```bash
mvn package \
  -Dmaven.wagon.http.ssl.insecure=true \
  -Dmaven.wagon.http.ssl.allowall=true \
  -Dmaven.resolver.transport=wagon
```

## 在 IDEA 中调试

1. **File → Project Structure → SDKs** 新增 *IntelliJ Platform Plugin SDK*，指向本地 2024.1+ 的 IDEA
2. 模块 SDK 设为该 SDK，语言级别 17
3. 新建 **Plugin** 运行配置，启动带插件的沙箱 IDE

注意：Plugin 运行配置跑的是 `target/classes`，**不是** jar。要验证「安装 jar 后是否正常」必须走 Install Plugin from Disk，否则改了 `plugin.xml` 也看不出差异。

## 项目结构

```
yuZh/
├── pom.xml
├── README.md            # 面向使用者
├── docs/DEVELOPMENT.md  # 本文件
├── LICENSE
├── png/                 # 图标母版与界面截图
└── src/main/
    ├── java/com/yuyu/yuzh/
    │   ├── actions/                        # 4 个快捷键动作 + 基类
    │   │   ├── AbstractYuZhAction.java     # 焦点判定，面板外自动置灰
    │   │   ├── PreviousItemAction.java
    │   │   ├── NextItemAction.java
    │   │   ├── ToggleCommentsAction.java
    │   │   └── HideToolWindowAction.java
    │   ├── model/
    │   │   ├── Article.java                # 内容 + 赞同 / 评论计数
    │   │   ├── Comment.java                # 评论 + 内联二级回复
    │   │   └── CommentPage.java            # 一页评论 + 是否还有更多 + 总数
    │   ├── service/
    │   │   ├── ZhihuFeedService.java       # 请求（节流 / 重试）、JSON 解析、HTML → 纯文本
    │   │   └── MarkdownExport.java         # 正文 / 评论导出 Markdown
    │   ├── settings/
    │   │   ├── YuZhSettings.java           # 字号 / 行距 / Cookie / 阅读位置
    │   │   ├── Bookmark.java               # 阅读位置书签（含内容快照）
    │   │   ├── YuZhSettingsComponent.java  # 设置页 UI
    │   │   ├── YuZhSettingsConfigurable.java
    │   │   └── YuZhSettingsListener.java   # 设置变更通知
    │   └── ui/
    │       ├── YuZhPanel.java              # 面板状态机：翻页、预取、评论、菜单
    │       ├── StyledContent.java          # StyledDocument 富文本排版
    │       └── YuZhToolWindowFactory.java
    └── resources/META-INF/
        ├── plugin.xml
        ├── pluginIcon.svg                  # 浅色主题图标
        ├── pluginIcon_dark.svg             # 深色主题图标
        └── yuZhToolWindow.svg              # 工具窗口图标
```

关键类分工：

- **`YuZhPanel`** 持有全部界面状态（列表、游标、评论缓存、加载标志），是唯一的 UI 状态机
- **`ZhihuFeedService`** 无状态，只负责「拿到 JSON 并变成模型」，节流与重试集中在私有方法 `requestJson`
- **`StyledContent`** 无状态，把模型渲染进 `StyledDocument`，不碰网络也不碰状态
- **`Bookmark`** 只存「一篇内容 + 滚动比例」，是唯一被持久化的阅读数据

## 工作原理

```
按键 / 点击
    │
    ▼
YuZhPanel（EDT） ──executeOnPooledThread──▶ ZhihuFeedService
    │                                           │
    │                                     节流 700ms
    │                                     重试 3 次（700ms × 次数退避）
    │                                           │
    │                             ┌─────────────┴──────────────┐
    │                             ▼                            ▼
    │              /api/v3/feed/topstory/recommend    /api/v4/comment_v5/{kind}/{id}/root_comment
    │                                                 （失败降级 /api/v4/{kind}/{id}/comments）
    ▼                                           │
invokeLater 回 EDT                              │
    ├─ jsoup 解析 HTML → 纯文本块 ◀──────────────┘
    ├─ StyledDocument 渲染
    └─ 写回阅读位置（滚动停止 600ms 后）
```

**模型层**：`Article`（标题、链接、作者、正文、`kind` / `targetId`、赞同数、评论数）、`Comment`（作者、内容、赞数、时间、回复数、内联回复）、`CommentPage`（本页数据、是否还有更多、下一页 offset、总数）。接口没给的计数记为 `Article.UNKNOWN`（-1），界面据此**不显示**。

**去重**：推荐流按链接去重；评论按「作者 + 内容」指纹去重。切换文章时评论整组作废，异步回填前会校验当前文章的 `key()`，防止串台。

**线程模型**：所有网络请求在后台池线程，结果统一 `invokeLater` 回 EDT 渲染。不在 EDT 发请求是这个插件最初最大的坑（原版会卡住整个 IDE）。

**节流与重试**：两次请求最小间隔 700ms（静态时间戳排队，预取与翻页互不阻塞）；429/5xx 退避重试最多 3 次；401/403 抛 `AuthException`，不重试也不降级。

**预取**：当前条目距列表末尾 ≤ 2 时触发，冷却 3 秒，失败静默忽略；结果追加到列表尾部，<kbd>D</kbd> 命中缓存即刻显示。

**评论接口**：优先 `comment_v5`（网页端在用，匿名可用性更好），非鉴权失败时降级到老的 `v4/{kind}/{id}/comments`。

## 排版实现

正文区域是 `JTextPane` + `StyledDocument`，按块类型套用样式：

| 块类型 | 识别方式 | 样式 |
|---|---|---|
| 小标题 | 行首尾为 `【】` | 加粗、字号 +1、段前 16 |
| 列表项 | 行首 `· ` | `•` 前缀 + 悬挂缩进 |
| 图片占位 | 行首 `[图片` | 暗色小字 |
| 普通段落 | 其余非空行 | 正文字号、段后 10 |
| 评论作者行 | 每条评论首个段落 | 加粗 + 「时间 · 赞数」灰色元信息 |
| 评论正文 | 评论内容 | 左缩进 12 |
| 二级回复 | `child_comments` | 再缩进 26、字号 −1 |

两个容易再次踩到的点：

- **段落属性必须显式写回段落**。只把缩进、段前段后间距设在字符样式上不生效，必须调 `StyledDocument.setParagraphAttributes(...)` 覆盖整段区间，否则内容会重新挤成一坨。
- **行距用 `StyleConstants.setLineSpacing`**，取值是「额外行距 ÷ 行高」的比例，所以设置页展示 1.00–2.20 的倍数，内部减 1 使用。

字体族与前景色取自 `UIUtil`；订阅 `LafManagerListener` 在主题切换时重建样式，并保持当前滚动比例。

## 已知技术限制

| 限制 | 原因 |
|---|---|
| 评论区偶发拿不到数据 | 部分接口有 `x-zse-96` 签名校验，算法在前端 JS 里 |
| 高频请求会被限流 | 知乎风控；已用节流 + 退避缓解 |
| 只覆盖回答与文章 | 视频、想法、广告没有通用正文与评论接口 |
| 接口随时可能变 | `api/v3`、`api/v4` 都是网页端内部接口，改版即失效；失效表现为可读气泡提示 |

## 发版清单

1. 改版本号：`pom.xml` 的 `<version>` + `plugin.xml` 的 `<change-notes>` 新增条目
2. 同步 README「更新记录」与顶部版本号
3. `mvn clean package`，确认 `target/yuZh-<version>.jar` 内含 `META-INF/plugin.xml` 与三个 SVG 图标
4. 本地 Install Plugin from Disk 实装验证一次（重点看工具窗口图标、快捷键、评论区）
5. 打 tag：`git tag v<version> && git push --tags`

## License

Apache License 2.0 ｜ Copyright 2026 yuyu
