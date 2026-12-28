# yuZh

**在 IntelliJ IDEA 右侧的工具窗口里读知乎。** 为编译、构建、跑测试的那几分钟设计：一条一条地翻推荐内容，顺手看一眼评论，需要时随时按 <kbd>W</kbd> 收起。

作者：**yuyu** ｜ 插件 ID：`com.yuyu.yuzh` ｜ 版本：**1.7.0**

---

## 目录

- [它解决什么问题](#它解决什么问题)
- [功能](#功能)
- [安装](#安装)
- [快速上手](#快速上手)
- [快捷键](#快捷键)
- [设置项](#设置项)
- [登录态：Cookie 怎么拿](#登录态cookie-怎么拿)
- [排版是怎么做的](#排版是怎么做的)
- [工作原理](#工作原理)
- [已知限制](#已知限制)
- [故障排查](#故障排查)
- [从源码构建](#从源码构建)
- [在 IDEA 里调试插件](#在-idea-里调试插件)
- [项目结构](#项目结构)
- [隐私](#隐私)
- [版本记录](#版本记录)
- [License](#license)

---

## 它解决什么问题

等编译的时候切浏览器刷知乎，代价是：焦点丢了、IDE 的报错提示看不到、回来还要重新找位置。

yuZh 把这件事收进 IDE 里：

- **不离开 IDE**：构建失败、测试报错的通知照常弹出，不会被覆盖
- **键盘驱动**：<kbd>D</kbd> 下一条、<kbd>S</kbd> 看评论、<kbd>W</kbd> 收起，全程不用鼠标
- **不抢按键**：四个单字母快捷键只在工具窗口获得焦点时生效，写代码时 <kbd>A</kbd> / <kbd>D</kbd> 照常输入
- **无等待感**：接近列表末尾时后台预取下一页

## 功能

| 能力 | 说明 |
|---|---|
| 推荐流 | 拉取知乎推荐内容，自动跳过没有正文的条目（纯视频、广告） |
| 分层排版 | 标题、小标题、段落、列表、评论作者、二级回复各有样式，不再是挤成一团的纯文本 |
| 排版可调 | 正文字号 10–40、行距倍数 1.00–2.20，改完立即生效，颜色跟随 IDE 主题 |
| 计数展示 | 头部显示作者、赞同数、评论数；每条评论显示自己的赞数 |
| 评论区 | 分页加载（每页 20 条），可按时间或热度排序，二级回复按层级缩进 |
| 阅读位置 | 关闭窗口或重启 IDE 后回到上次读到的那篇与滚动位置 |
| 预取 | 距末尾还剩 2 条时静默拉下一页，<kbd>D</kbd> 基本即时 |
| 复制与导出 | 右键正文：复制选中、复制纯文本、复制为 Markdown、导出 `.md` |
| 请求节流 | 请求最小间隔 700ms，429/5xx 退避重试最多 3 次 |
| 失败提示 | 401/403、限流、解析失败都以气泡通知说明原因和处理办法 |

## 安装

**从构建产物安装**

1. **Settings → Plugins → ⚙ → Install Plugin from Disk…**
2. 选择 `yuZh-1.7.0.jar`
3. 重启 IDE

> **从旧版本升级（zine / zhFish）**：插件 ID 在 1.7.0 改成了 `com.yuyu.yuzh`，IDE 会把它当作全新插件，不会覆盖安装。请先在 Plugins 列表里卸载旧版，再安装新 jar。因为设置文件也换了（`yuZh.xml`），**Cookie 和自定义快捷键需要重新配置一次**。

安装后工具窗口出现在 IDE 右侧，名字就是 **yuZh**。

## 快速上手

1. 打开右侧 **yuZh** 工具窗口
2. 按 <kbd>D</kbd> 拉取第一批内容
3. <kbd>A</kbd> / <kbd>D</kbd> 上下切换，<kbd>S</kbd> 进评论区、再按一次回正文
4. <kbd>W</kbd> 收起窗口

如果提示「知乎拒绝了这次请求」或「没有取到内容」，多半是没填 Cookie —— 见下文。

## 快捷键

| 操作 | 默认键位 | Action ID |
|---|---|---|
| 上一条内容 | <kbd>A</kbd>（别名 <kbd>↑</kbd>） | `yuZh.PreviousItem` |
| 下一条内容 | <kbd>D</kbd>（别名 <kbd>↓</kbd>） | `yuZh.NextItem` |
| 打开 / 关闭评论区 | <kbd>S</kbd>（别名 <kbd>C</kbd>） | `yuZh.ToggleComments` |
| 收起工具窗口 | <kbd>W</kbd> | `yuZh.HideToolWindow` |

四个快捷键都注册为标准的 `AnAction`，**Settings → Keymap** 搜索 `yuZh` 即可改绑、追加第二套键位或解绑。

**为什么不会干扰写代码**：动作的 `update()` 会从当前焦点组件沿父级往上找挂在本面板上的客户端属性（`yuZh.panel`）。焦点不在工具窗口内时动作置灰，IDEA 不会吞掉这次按键，字母照常输入到编辑器。

<kbd>A</kbd> / <kbd>D</kbd> 是「上一条 / 下一条内容」，不是「滚动一屏」。内容按条目组织，翻条目比翻页更符合使用节奏。

## 设置项

**Settings → Tools → yuZh**

| 设置 | 范围 / 默认 | 说明 |
|---|---|---|
| 正文字号 | 10–40，默认 16 | 同时影响标题与元信息（按比例派生） |
| 行距倍数 | 1.00–2.20，默认 1.35 | 段落内每行的额外行距，值越大越松 |
| 知乎 Cookie | 文本 | 登录态；留空只能拿到有限的公开内容 |

设置保存在 IDE 配置目录的 `options/yuZh.xml`（由 `@State(name = "YuZhSettings", storages = @Storage("yuZh.xml"))` 声明），阅读位置书签也在同一个文件里，不会上传到任何地方。

## 登录态：Cookie 怎么拿

推荐流和评论区都依赖登录态。

1. 浏览器打开并登录 `https://www.zhihu.com`
2. <kbd>F12</kbd> → **Application 或存储 → Cookies → https://www.zhihu.com**
3. 复制 `z_c0` 的值，或直接在 **Network** 面板里复制某次请求的整段 `Cookie` 请求头
4. 粘贴到 **Settings → Tools → yuZh**，Apply

不带 Cookie 时推荐接口经常直接返回错误体，插件会把它转成可读提示并弹气泡，而不是静默失败。

## 排版是怎么做的

正文区域是一个 `JTextPane` + `StyledDocument`，按块类型套用不同样式（`ui/StyledContent`）：

| 块类型 | 识别方式 | 样式 |
|---|---|---|
| 小标题 | 行首尾为 `【】` | 加粗、字号 +1、段前 16 |
| 列表项 | 行首 `· ` | `•` 前缀 + 悬挂缩进 |
| 图片占位 | 行首 `[图片` | 暗色小字 |
| 普通段落 | 其余非空行 | 正文字号、段后 10 |
| 评论作者行 | 每条评论的首个段落 | 加粗 + 「时间 · 赞数」灰色元信息 |
| 评论正文 | 评论内容 | 左缩进 12 |
| 二级回复 | `child_comments` | 再缩进 26、字号 −1 |

两个实现细节值得记一笔：

- **段落属性必须显式写回段落**。只把缩进、段前段后间距设在字符样式上不生效，必须用 `StyledDocument.setParagraphAttributes(...)` 覆盖整段区间，否则正文会重新挤成一坨。
- **行距用 `StyleConstants.setLineSpacing`**，取值是「额外行距 ÷ 行高」的比例，所以设置里暴露的是 1.00–2.20 的倍数字面值，内部减 1 后使用。

字体族与前景色取自 `UIUtil`，因此浅色 / 深色主题切换时会重建样式（订阅 `LafManagerListener`），并保持当前滚动比例不变。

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

**模型层**：`Article`（标题、链接、作者、正文、`kind` / `targetId`、赞同数、评论数）、`Comment`（作者、内容、赞数、时间、回复数、内联回复）、`CommentPage`（本页数据、是否还有更多、下一页 offset、总数）。接口没给的计数记为 `Article.UNKNOWN`（-1），界面据此**不显示**，而不是显示成 0。

**去重**：推荐流按链接去重；评论按「作者 + 内容」指纹去重。切换文章时评论整组作废，异步回填前会校验当前文章的 `key()`，避免串台。

**线程模型**：所有网络请求在后台池线程执行，结果统一 `invokeLater` 回 EDT 渲染。不在 EDT 里发请求是这个插件最初最大的坑（原版会卡住整个 IDE）。

**预取**：当前条目距列表末尾 ≤ 2 时触发，冷却 3 秒，失败静默忽略；预取结果追加到列表尾部，<kbd>D</kbd> 命中缓存即刻显示。

**评论接口**：优先 `comment_v5`（网页端在用，匿名可用性更好），失败时降级到老的 `v4/{kind}/{id}/comments`；401/403 直接上抛，不做无意义的降级重试。

## 已知限制

| 限制 | 原因 | 现状 |
|---|---|---|
| 评论区有时拿不到数据 | 知乎部分接口有 `x-zse-96` 签名校验，签名算法在前端 JS 里 | 插件侧没有稳定解法；已优先使用匿名可用性更好的 `comment_v5` |
| 高频翻页可能被限流 | 知乎风控 | 最小请求间隔 700ms + 429/5xx 退避重试 |
| 只覆盖回答和文章 | 视频、想法、广告没有通用正文与评论接口 | 解析时直接跳过 |
| 单字母快捷键在别处失效 | 焦点判定是有意设计 | 需要先在工具窗口内点一下再按 |
| 不缓存整条推荐流 | 避免配置膨胀 | 只持久化「上次读到的那一篇 + 滚动比例」 |

**接口随时可能变**：`api/v3`、`api/v4` 都是网页端内部接口，知乎改版就可能失效。失效时的表现是气泡提示「返回内容不是 JSON」「没有取到内容」，而不是崩溃。

## 故障排查

| 现象 | 处理 |
|---|---|
| 换了 jar，装完还是旧界面 | 拖 jar 到 IDE 只是打开文件。必须 **Install Plugin from Disk**；同 ID 会提示升级，重启生效。若仍不对，先 Uninstall 再装，或 **File → Invalidate Caches** |
| 工具窗口图标还是旧的 | Invalidate Caches / Restart。图标是 SVG，重新加载后即更新 |
| 按 D 没反应 | 焦点是否在工具窗口内（先在正文区点一下）；Keymap 里 `yuZh` 是否被解绑或与其他插件冲突 |
| 提示 401 / 403 | Cookie 失效或未填，重新复制 `z_c0` |
| 提示「返回内容不是 JSON」 | 接口返回了登录页 HTML，通常仍是 Cookie 问题 |
| 评论加载失败但正文正常 | 正常现象，评论接口限制更严；可在浏览器打开原文查看 |
| 正文是空的 | 该条目只有图片或视频，界面会给出提示，按 <kbd>D</kbd> 跳过 |
| 导出 `.md` 失败 | 目标目录无写权限，换目录重试 |

## 从源码构建

```bash
mvn clean package
# 产物：target/yuZh-1.7.0.jar
```

**要求**：JDK 17（`maven.compiler.release=17`）、Maven 3.6+。首次构建会从 JetBrains 仓库下载 `ideaIC` 2024.1（约 600 MB，仅一次），之后走 `~/.m2` 缓存。

**为什么是这套构建方式**：IntelliJ 平台官方只提供 Gradle 插件，Maven 侧没有能自动挂载 IDE SDK classpath 的官方插件。本工程的流水线是：

1. `maven-dependency-plugin` 解压 `ideaIC`（`type=zip`、`scope=provided`）到 `target/idea`
2. `maven-dependency-plugin` 把运行期依赖（hutool-http / hutool-json / hutool-core / jsoup）复制到 `target/deps`
3. `maven-antrun-plugin` 以 `target/idea/lib/*.jar` + `target/deps/*.jar` 为 classpath 直接调用 `<javac>` 编译
4. `maven-compiler-plugin` 用 `<skipMain>true</skipMain>` 让位，避免重复编译报错
5. `maven-shade-plugin` 打出包含依赖的 fat jar，`META-INF/plugin.xml` 与图标一并进包

**依赖**：`hutool-http` + `hutool-json`（不用 `hutool-all`，避免打进无关模块）、`jsoup`（HTML 解析）。三者都是 `compile` 范围并被 shade 进 jar，安装后无需额外下载。

**如果构建卡在 TLS 证书**（公司代理常见的 `PKIX path building failed`）：

```bash
mvn package \
  -Dmaven.wagon.http.ssl.insecure=true \
  -Dmaven.wagon.http.ssl.allowall=true \
  -Dmaven.resolver.transport=wagon
```

## 在 IDEA 里调试插件

1. **File → Project Structure → SDKs** 新增 *IntelliJ Platform Plugin SDK*，指向本地 2024.1+ 的 IDEA
2. 模块 SDK 设为该 SDK，语言级别 17
3. 新建 **Plugin** 运行配置，即可启动带插件的沙箱 IDE
4. 改完代码后 **Build → Prepare Plugin Module For Deployment**，或直接 `mvn package` 再验证 jar

注意：用 *Plugin* 运行配置跑起来的是 `target/classes`，**不是** jar。要验证「安装 jar 后是否正常」，必须走 Install Plugin from Disk，否则改了 `plugin.xml` 也看不出差异。

## 项目结构

```
yuZh/
├── pom.xml
├── README.md
├── LICENSE
├── png/                                   # 图标母版与界面截图
└── src/main/
    ├── java/com/yuyu/yuzh/
    │   ├── actions/                        # 4 个快捷键动作 + 基类
    │   │   ├── AbstractYuZhAction.java     # 焦点判定，面板外自动置灰
    │   │   ├── PreviousItemAction.java
    │   │   ├── NextItemAction.java
    │   │   ├── ToggleCommentsAction.java
    │   │   └── HideToolWindowAction.java
    │   ├── model/
    │   │   ├── Article.java                # 一条内容 + 赞同 / 评论计数
    │   │   ├── Comment.java                # 一条评论 + 内联二级回复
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

关键类的分工：

- **`YuZhPanel`** 持有全部界面状态（列表、游标、评论缓存、加载标志），也是唯一的 UI 状态机
- **`ZhihuFeedService`** 无状态，只负责「拿到 JSON 并变成模型」，节流与重试集中在私有方法 `requestJson`
- **`StyledContent`** 无状态，把模型渲染进 `StyledDocument`，不碰网络也不碰状态
- **`Bookmark`** 只存「一篇内容 + 滚动比例」，是唯一被持久化的阅读数据

## 隐私

- Cookie 只存在本机 IDE 配置目录（`options/yuZh.xml`），不经过任何第三方服务器
- 请求由插件直接发往 `www.zhihu.com`，没有中转、没有统计上报
- 阅读位置只保存在本地
- 插件对知乎账号只读，不写入任何数据

## 版本记录

**1.7.0**
- 插件更名为 **yuZh**，作者 yuyu
- 插件 ID 迁移为 `com.yuyu.yuzh`，Java 包名同步为 `com.yuyu.yuzh`
- 工具窗口 ID、Action ID（`yuZh.*`）、设置文件（`yuZh.xml`）一并迁移
- 因 ID 变化，升级方式为「卸载旧版 → 安装新版」，Cookie 需重填一次
- 重写本文档

**1.6.0**
- 排版重做：标题、正文、小标题、列表、评论作者与二级回复分层渲染，字号与行距可调，跟随 IDE 主题
- 正文头部与每条评论显示点赞数
- 评论区支持按时间 / 热度排序，二级回复按层级缩进
- 新增阅读位置记忆，重开窗口恢复上次读到的那篇与滚动位置
- 新增预取，接近列表末尾时提前拉取下一页
- 新增右键菜单：复制选中 / 纯文本 / Markdown、导出 Markdown 文件
- 请求层新增节流与退避重试

**1.5.2**
- 图标改为纯矢量绘制，无位图依赖

**1.5.1**
- 更换为字母 Z 主题的插件图标与工具窗口图标

**1.5.0**
- 快捷键改为标准 Action 注册，支持 Settings → Keymap 自定义
- 作者统一为 yuyu，重写文案与错误提示

**1.4.1**
- 新增老板键 <kbd>W</kbd>、<kbd>A</kbd>/<kbd>D</kbd> 前后切换、<kbd>S</kbd> 切换评论区

**1.4.0**
- 新增评论区，按 `answers` / `articles` 调用对应接口，支持分页

**1.3.0**
- Maven 化，适配 2024.1+
- 修复：请求阻塞 EDT、正文丢失、非问答内容导致整批失败、末条不可见、按键无响应
- 正文改用 jsoup 解析，新增 Cookie 设置与失败通知

## License

见 [LICENSE](LICENSE)。
