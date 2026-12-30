package com.yuyu.yuzh.ui;

import com.intellij.ide.BrowserUtil;
import com.intellij.ide.ui.LafManagerListener;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileWrapper;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.messages.MessageBusConnection;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import com.yuyu.yuzh.model.Article;
import com.yuyu.yuzh.model.Comment;
import com.yuyu.yuzh.model.CommentPage;
import com.yuyu.yuzh.service.MarkdownExport;
import com.yuyu.yuzh.service.ZhihuFeedService;
import com.yuyu.yuzh.service.ZhihuFeedService.FeedException;
import com.yuyu.yuzh.settings.Bookmark;
import com.yuyu.yuzh.settings.YuZhSettings;
import com.yuyu.yuzh.settings.YuZhSettingsListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollBar;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.KeyboardFocusManager;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 知乎内容面板：常驻头部（标题 + 作者 + 赞同 / 评论数）、正文、可切换的评论区。
 *
 * <p>排版走 {@link StyledContent} 的富文本样式，标题、段落、列表、评论作者与
 * 回复各有层级；字号与行距来自设置，颜色跟随 IDE 主题。</p>
 *
 * <p>网络请求全部在后台线程执行，结果回到 EDT 渲染；请求之间由
 * {@link ZhihuFeedService} 统一节流与退避重试。翻到接近列表末尾时会静默预取下一页，
 * 让 D 键基本没有等待感。</p>
 *
 * @author yuyu
 */
public final class YuZhPanel implements Disposable {

    private static final String NOTIFICATION_GROUP = "yuZh.notifications";

    /**
     * 挂在根面板上的客户端属性名，供动作定位面板实例。
     */
    public static final String CLIENT_PROPERTY_KEY = "yuZh.panel";

    /** 离列表末尾还剩几条时开始预取下一页 */
    private static final int PREFETCH_THRESHOLD = 2;

    /** 两次预取之间至少间隔多久，避免用户来回翻页时反复打请求 */
    private static final long PREFETCH_COOLDOWN_MILLIS = 3_000L;

    /** 滚动停止多久后记录阅读位置 */
    private static final int BOOKMARK_DELAY_MILLIS = 600;

    private final Project project;
    private final ToolWindow toolWindow;

    private final JPanel root = new JPanel(new BorderLayout(0, JBUI.scale(2)));
    private final JTextArea titleArea = new JTextArea(2, 0);
    private final JBLabel metaLabel = new JBLabel();
    private final JTextPane contentPane = new JTextPane();
    private final StyledDocument document = contentPane.getStyledDocument();
    private final JBScrollPane scrollPane;
    private final JBLabel statusLabel = new JBLabel(" ");

    private final JButton prevButton = new JButton("上一条");
    private final JButton nextButton = new JButton("下一条");
    private final JButton commentsButton = new JButton("评论");
    private final JButton orderButton = new JButton("按热度");
    private final JButton moreCommentsButton = new JButton("更多评论");
    private final JButton openButton = new JButton("原文");
    private final JButton closeButton = new JButton("收起");

    private final List<Article> articles = new ArrayList<>();
    private final Set<String> seenKeys = new HashSet<>();

    /** 当前文章的评论；切到别的文章时整组作废 */
    private final List<Comment> comments = new ArrayList<>();
    private CommentPage lastCommentPage;
    private String commentsFor = "";
    private boolean commentsHasMore;
    private int commentsNextOffset;
    private boolean showingComments;
    private boolean byHot;

    /** 从书签恢复出来、还不在推荐列表里的那一条 */
    private Article restoredArticle;

    private final MessageBusConnection connection;
    private final Timer bookmarkTimer;

    private int index = -1;
    private volatile boolean loading;
    private volatile boolean prefetching;
    private volatile long lastPrefetchAt;

    public YuZhPanel(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        this.project = project;
        this.toolWindow = toolWindow;

        scrollPane = new JBScrollPane(contentPane);
        scrollPane.setBorder(JBUI.Borders.empty());
        scrollPane.getVerticalScrollBar().setUnitIncrement(JBUI.scale(24));

        buildUi();
        applyTypography();

        prevButton.addActionListener(e -> previous());
        nextButton.addActionListener(e -> next());
        commentsButton.addActionListener(e -> toggleComments());
        orderButton.addActionListener(e -> toggleCommentOrder());
        moreCommentsButton.addActionListener(e -> loadComments(true));
        openButton.addActionListener(e -> openCurrentInBrowser());
        closeButton.addActionListener(e -> hideWindow());

        installContextMenu();

        bookmarkTimer = new Timer(BOOKMARK_DELAY_MILLIS, e -> saveBookmark());
        bookmarkTimer.setRepeats(false);
        scrollPane.getVerticalScrollBar().addAdjustmentListener(e -> {
            if (bookmarkTimer != null) {
                bookmarkTimer.restart();
            }
        });

        connection = ApplicationManager.getApplication().getMessageBus().connect(this);
        connection.subscribe(YuZhSettingsListener.TOPIC, this::applyTypography);
        connection.subscribe(LafManagerListener.TOPIC, (LafManagerListener) source -> applyTypography());

        resetCommentState();
        setBusy(false);
        moreCommentsButton.setVisible(false);
        orderButton.setVisible(false);
        restoreBookmark();

        if (restoredArticle == null) {
            statusLabel.setText("按 D 拉取内容 · Alt+W 收起");
        }
    }

    private void buildUi() {
        titleArea.setEditable(false);
        titleArea.setLineWrap(true);
        titleArea.setWrapStyleWord(true);
        titleArea.setOpaque(false);
        titleArea.setBorder(BorderFactory.createEmptyBorder());
        titleArea.setFocusable(false);

        contentPane.setEditable(false);
        contentPane.setBorder(JBUI.Borders.empty(10, 14, 12, 14));

        metaLabel.setForeground(UIUtil.getContextHelpForeground());
        statusLabel.setForeground(UIUtil.getContextHelpForeground());

        JPanel header = new JPanel(new BorderLayout(0, JBUI.scale(2)));
        header.setBorder(JBUI.Borders.empty(10, 14, 6, 14));
        header.add(titleArea, BorderLayout.NORTH);
        header.add(metaLabel, BorderLayout.CENTER);

        // 主操作与辅助操作分两行：窗口拉窄时按钮自动换行，不会被挤没
        JPanel navigation = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, JBUI.scale(6), 0));
        navigation.add(prevButton);
        navigation.add(nextButton);
        navigation.add(commentsButton);
        JPanel navRow = new JPanel(new BorderLayout());
        navRow.setBorder(JBUI.Borders.empty(4, 14, 0, 14));
        navRow.add(navigation, BorderLayout.CENTER);
        navRow.add(closeButton, BorderLayout.EAST);

        JPanel contextual = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, JBUI.scale(6), 0));
        contextual.add(moreCommentsButton);
        contextual.add(orderButton);
        contextual.add(openButton);

        JPanel statusRow = new JPanel(new BorderLayout(JBUI.scale(8), 0));
        statusRow.setBorder(JBUI.Borders.empty(6, 14, 0, 14));
        statusRow.add(statusLabel, BorderLayout.CENTER);
        statusRow.add(contextual, BorderLayout.EAST);

        for (JButton button : new JButton[]{prevButton, nextButton, commentsButton,
                moreCommentsButton, orderButton, openButton, closeButton}) {
            button.setFocusable(false);
            button.setMargin(JBUI.insets(2, 8));
        }

        JPanel south = new JPanel();
        south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
        south.add(statusRow);
        south.add(navRow);
        south.setBorder(JBUI.Borders.emptyBottom(8));

        root.putClientProperty(CLIENT_PROPERTY_KEY, this);
        root.add(header, BorderLayout.NORTH);
        root.add(scrollPane, BorderLayout.CENTER);
        root.add(south, BorderLayout.SOUTH);
    }

    /**
     * 正文区的右键菜单：复制、导出 Markdown、跳原文。
     */
    private void installContextMenu() {
        contentPane.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }

            private void maybeShowPopup(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                JPopupMenu menu = new JPopupMenu();
                String selected = contentPane.getSelectedText();
                JMenuItem copySelection = new JMenuItem("复制选中内容");
                copySelection.setEnabled(selected != null && !selected.isEmpty());
                copySelection.addActionListener(a -> copyToClipboard(selected));
                menu.add(copySelection);

                JMenuItem copyAll = new JMenuItem(showingComments ? "复制全部评论（纯文本）" : "复制正文（纯文本）");
                copyAll.addActionListener(a -> copyToClipboard(plainText()));
                menu.add(copyAll);

                JMenuItem copyMarkdown = new JMenuItem("复制为 Markdown");
                copyMarkdown.addActionListener(a -> copyToClipboard(buildMarkdown()));
                menu.add(copyMarkdown);

                menu.addSeparator();
                JMenuItem export = new JMenuItem("导出 Markdown…");
                export.addActionListener(a -> exportMarkdown());
                menu.add(export);

                JMenuItem open = new JMenuItem("在浏览器中打开原文");
                open.setEnabled(currentArticle() != null && !currentArticle().getUrl().isEmpty());
                open.addActionListener(a -> openCurrentInBrowser());
                menu.add(open);

                menu.show(contentPane, e.getX(), e.getY());
            }
        });
    }

    @Nullable
    public static YuZhPanel findFocusedPanel() {
        return findPanel(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
    }

    @Nullable
    public static YuZhPanel findPanel(@Nullable Component component) {
        while (component != null) {
            if (component instanceof JComponent) {
                Object owner = ((JComponent) component).getClientProperty(CLIENT_PROPERTY_KEY);
                if (owner instanceof YuZhPanel) {
                    return (YuZhPanel) owner;
                }
            }
            component = component.getParent();
        }
        return null;
    }

    /**
     * 保存当前阅读位置并收起工具窗口。
     */
    public void hideWindow() {
        saveBookmark();
        toolWindow.hide();
    }

    // ---------------------------------------------------------------- 排版

    /**
     * 按设置重建字体与样式，并尽量保持用户当前的滚动位置。
     */
    private void applyTypography() {
        double ratio = currentScrollRatio();
        YuZhSettings settings = YuZhSettings.getInstance();
        int size = settings.getFontSize();
        Font base = UIUtil.getLabelFont();

        titleArea.setFont(base.deriveFont(Font.BOLD, size + 2f));
        metaLabel.setFont(base.deriveFont(Math.max(10, size - 2)));
        contentPane.setFont(base.deriveFont((float) size));
        contentPane.setBackground(UIUtil.getPanelBackground());
        contentPane.setForeground(UIUtil.getLabelForeground());

        rerender();
        applyScrollRatio(ratio);
    }

    private StyledContent.Theme theme() {
        YuZhSettings settings = YuZhSettings.getInstance();
        return new StyledContent.Theme(settings.getFontSize(), settings.getLineSpacing());
    }

    private void rerender() {
        Article article = currentArticle();
        if (article == null) {
            StyledContent.clear(document);
            return;
        }
        if (showingComments) {
            StyledContent.renderComments(document, article, comments, lastCommentPage, byHot, theme());
        } else {
            StyledContent.renderArticle(document, article, theme());
        }
        contentPane.setCaretPosition(0);
    }

    // ---------------------------------------------------------------- 正文

    public void previous() {
        if (loading) {
            return;
        }
        if (index > 0) {
            index--;
            showArticle(articles.get(index), 0d);
        } else {
            statusLabel.setText(index < 0
                    ? "这里是上次读到的位置，按 D 继续拉新内容"
                    : "已经是第一条了");
        }
    }

    public void next() {
        if (loading) {
            return;
        }
        if (index + 1 < articles.size()) {
            index++;
            showArticle(articles.get(index), 0d);
            maybePrefetch();
            return;
        }
        loadMoreArticles();
    }

    private void loadMoreArticles() {
        loading = true;
        setBusy(true);
        statusLabel.setText("正在向知乎请求内容…");

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<Article> fetched = null;
            String error = null;
            try {
                fetched = ZhihuFeedService.fetchRecommend();
            } catch (FeedException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "解析知乎返回内容出错：" + e.getMessage();
            } finally {
                loading = false;
            }

            List<Article> result = fetched;
            String message = error;
            ApplicationManager.getApplication().invokeLater(() -> {
                setBusy(false);
                if (message != null) {
                    statusLabel.setText(message);
                    notifyWarning(message);
                    return;
                }
                int added = appendNewArticles(result);
                if (added == 0) {
                    statusLabel.setText("没有拿到新内容，稍后再按一次 D");
                    return;
                }
                index++;
                showArticle(articles.get(index), 0d);
                maybePrefetch();
            });
        });
    }

    /**
     * 静默预取下一页：只在接近列表末尾时触发，失败不打扰用户。
     */
    private void maybePrefetch() {
        if (loading || prefetching || articles.isEmpty()) {
            return;
        }
        if (articles.size() - 1 - index > PREFETCH_THRESHOLD) {
            return;
        }
        if (System.currentTimeMillis() - lastPrefetchAt < PREFETCH_COOLDOWN_MILLIS) {
            return;
        }
        prefetching = true;
        lastPrefetchAt = System.currentTimeMillis();

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<Article> fetched = null;
            try {
                fetched = ZhihuFeedService.fetchRecommend();
            } catch (Exception ignored) {
                // 预取是锦上添花，失败就等用户按 D 时再拉
            }
            List<Article> result = fetched;
            ApplicationManager.getApplication().invokeLater(() -> {
                try {
                    if (result != null) {
                        appendNewArticles(result);
                    }
                } finally {
                    prefetching = false;
                }
            });
        });
    }

    /**
     * @return 实际新增的条数（按链接去重，避免反复请求拿到重复内容）
     */
    private int appendNewArticles(List<Article> fetched) {
        if (fetched == null) {
            return 0;
        }
        int added = 0;
        for (Article article : fetched) {
            if (seenKeys.add(article.key())) {
                articles.add(article);
                added++;
            }
        }
        return added;
    }

    private void showArticle(@NotNull Article article, double scrollRatio) {
        showingComments = false;
        commentsButton.setText("评论");
        orderButton.setVisible(false);
        moreCommentsButton.setVisible(false);

        setTitle(article.getTitle());
        metaLabel.setText(html(StyledContent.articleMeta(article)));

        StyledContent.renderArticle(document, article, theme());
        contentPane.setCaretPosition(0);
        applyScrollRatio(scrollRatio);

        openButton.setEnabled(!article.getUrl().isEmpty());
        commentsButton.setEnabled(article.isCommentable());
        commentsButton.setToolTipText(article.isCommentable() ? "查看这条内容的评论" : "这条内容没有可用的评论区");
        updateStatus();
        saveBookmark();
    }

    /**
     * 标题按实际宽度估算占几行，短标题不留多余空白，长标题最多让出三行。
     */
    private void setTitle(String title) {
        titleArea.setText(title);
        titleArea.setCaretPosition(0);
        int width = titleArea.getWidth() > 0
                ? titleArea.getWidth()
                : Math.max(JBUI.scale(160), root.getWidth() - JBUI.scale(28));
        int textWidth = titleArea.getFontMetrics(titleArea.getFont()).stringWidth(title);
        int rows = Math.min(3, Math.max(1, (int) Math.ceil((double) textWidth / Math.max(1, width))));
        if (titleArea.getRows() != rows) {
            titleArea.setRows(rows);
            titleArea.revalidate();
        }
    }

    private String html(String text) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html>" + escaped + "</html>";
    }

    // ---------------------------------------------------------------- 评论

    @Nullable
    private Article currentArticle() {
        if (index >= 0 && index < articles.size()) {
            return articles.get(index);
        }
        return restoredArticle;
    }

    public void toggleComments() {
        Article article = currentArticle();
        if (article == null) {
            statusLabel.setText("还没有内容，先按 D 拉一条");
            return;
        }
        if (loading) {
            return;
        }
        if (showingComments) {
            showingComments = false;
            commentsButton.setText("评论");
            orderButton.setVisible(false);
            moreCommentsButton.setVisible(false);
            StyledContent.renderArticle(document, article, theme());
            contentPane.setCaretPosition(0);
            updateStatus();
            return;
        }
        if (!article.isCommentable()) {
            statusLabel.setText("这条内容没有可用的评论区");
            return;
        }
        // 同一篇文章的评论已经在缓存里，直接展示，不再打请求
        if (article.key().equals(commentsFor) && !comments.isEmpty()) {
            showingComments = true;
            commentsButton.setText("返回正文");
            orderButton.setVisible(true);
            renderComments();
            return;
        }

        resetCommentState();
        showingComments = true;
        commentsButton.setText("返回正文");
        orderButton.setVisible(true);
        commentsFor = article.key();
        loadComments(false);
    }

    /**
     * 切换评论排序：时间 / 热度，切换后从头重新加载。
     */
    private void toggleCommentOrder() {
        Article article = currentArticle();
        if (article == null || loading) {
            return;
        }
        byHot = !byHot;
        orderButton.setText(byHot ? "按时间" : "按热度");
        resetCommentState();
        showingComments = true;
        commentsButton.setText("返回正文");
        orderButton.setVisible(true);
        if (article.isCommentable()) {
            commentsFor = article.key();
            loadComments(false);
        }
    }

    private void resetCommentState() {
        comments.clear();
        lastCommentPage = null;
        commentsFor = "";
        commentsHasMore = false;
        commentsNextOffset = 0;
        showingComments = false;
        moreCommentsButton.setVisible(false);
        commentsButton.setText("评论");
        orderButton.setText(byHot ? "按时间" : "按热度");
    }

    private void loadComments(boolean append) {
        Article article = currentArticle();
        if (article == null || loading) {
            return;
        }
        if (append && !commentsHasMore) {
            return;
        }
        final String key = article.key();
        final int offset = append ? commentsNextOffset : 0;
        final boolean hot = byHot;
        final boolean viewingComments = showingComments;

        loading = true;
        setBusy(true);
        statusLabel.setText(append ? "加载更多评论…" : "正在加载评论…");

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            CommentPage page = null;
            String error = null;
            try {
                page = ZhihuFeedService.fetchComments(article, offset, hot);
            } catch (FeedException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "解析评论出错：" + e.getMessage();
            } finally {
                loading = false;
            }

            CommentPage result = page;
            String message = error;
            ApplicationManager.getApplication().invokeLater(() -> {
                setBusy(false);
                Article now = currentArticle();
                if (now == null || !key.equals(now.key())) {
                    // 加载期间用户已经翻到别的内容，丢弃这次结果
                    return;
                }
                if (message != null) {
                    statusLabel.setText(message);
                    notifyWarning(message);
                    if (!append) {
                        showingComments = false;
                        commentsButton.setText("评论");
                        orderButton.setVisible(false);
                        StyledContent.renderArticle(document, now, theme());
                        contentPane.setCaretPosition(0);
                    }
                    return;
                }
                if (result == null) {
                    return;
                }
                if (!append) {
                    comments.clear();
                }
                comments.addAll(dedupe(result.getComments()));
                lastCommentPage = result;
                commentsHasMore = result.hasMore();
                commentsNextOffset = result.getNextOffset();
                if (viewingComments && showingComments) {
                    renderComments();
                } else {
                    // 用户已经返回正文，结果先留在缓存里，下次按 S 直接用
                    updateStatus();
                }
            });
        });
    }

    private List<Comment> dedupe(List<Comment> page) {
        List<Comment> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Comment comment : page) {
            String fingerprint = comment.getAuthor() + "|" + comment.getContent();
            if (seen.add(fingerprint)) {
                result.add(comment);
            }
        }
        return result;
    }

    private void renderComments() {
        Article article = currentArticle();
        if (article == null) {
            return;
        }
        StyledContent.renderComments(document, article, comments, lastCommentPage, byHot, theme());
        contentPane.setCaretPosition(0);
        scrollPane.getVerticalScrollBar().setValue(0);
        moreCommentsButton.setVisible(commentsHasMore);
        updateStatus();
    }

    private void updateStatus() {
        if (currentArticle() == null) {
            return;
        }
        if (index < 0) {
            statusLabel.setText(showingComments ? "评论 · 上次读到的内容" : "上次读到的内容 · 按 D 继续");
            return;
        }
        String prefix = showingComments ? "评论 · " : "";
        statusLabel.setText(prefix + "第 " + (index + 1) + " 条 / 已缓存 " + articles.size() + " 条");
    }

    // ---------------------------------------------------------------- 书签

    private void saveBookmark() {
        Article article = currentArticle();
        if (article == null) {
            return;
        }
        YuZhSettings.getInstance().setBookmark(Bookmark.of(article, currentScrollRatio()));
    }

    private void restoreBookmark() {
        Bookmark bookmark = YuZhSettings.getInstance().getBookmark();
        if (!bookmark.isValid()) {
            return;
        }
        restoredArticle = bookmark.toArticle();
        showArticle(restoredArticle, bookmark.getScrollRatio());
        statusLabel.setText("已恢复上次阅读位置 · 按 D 继续");
    }

    private double currentScrollRatio() {
        JScrollBar bar = scrollPane.getVerticalScrollBar();
        int range = bar.getMaximum() - bar.getVisibleAmount() - bar.getMinimum();
        if (range <= 0) {
            return 0d;
        }
        return Math.max(0d, Math.min(1d, (double) (bar.getValue() - bar.getMinimum()) / range));
    }

    private void applyScrollRatio(double ratio) {
        if (ratio <= 0d) {
            scrollPane.getVerticalScrollBar().setValue(0);
            return;
        }
        // 文本布局要等一轮 EDT 之后滚动条范围才准确，所以这里排队两次
        SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scrollPane.getVerticalScrollBar();
            int range = bar.getMaximum() - bar.getVisibleAmount() - bar.getMinimum();
            if (range > 0) {
                bar.setValue(bar.getMinimum() + (int) Math.round(ratio * range));
            }
        }));
    }

    // ---------------------------------------------------------------- 导出

    private String plainText() {
        Article article = currentArticle();
        if (article == null) {
            return "";
        }
        if (!showingComments) {
            return article.getContent();
        }
        StringBuilder sb = new StringBuilder();
        for (Comment comment : comments) {
            sb.append(comment.getAuthor()).append(':').append('\n').append(comment.getContent()).append("\n\n");
        }
        return sb.toString().trim();
    }

    private String buildMarkdown() {
        Article article = currentArticle();
        if (article == null) {
            return "";
        }
        return showingComments
                ? MarkdownExport.comments(article, comments, lastCommentPage, byHot)
                : MarkdownExport.article(article);
    }

    private void copyToClipboard(String text) {
        if (text == null || text.isEmpty()) {
            statusLabel.setText("没有可复制的内容");
            return;
        }
        CopyPasteManager.getInstance().setContents(new StringSelection(text));
        statusLabel.setText("已复制到剪贴板");
    }

    private void exportMarkdown() {
        Article article = currentArticle();
        if (article == null) {
            return;
        }
        String markdown = buildMarkdown();
        String baseName = MarkdownExport.suggestedFileName(article);
        if (showingComments) {
            baseName = baseName + "-评论";
        }
        FileSaverDescriptor descriptor = new FileSaverDescriptor("导出为 Markdown", "选择保存位置", "md");
        VirtualFileWrapper wrapper = FileChooserFactory.getInstance()
                .createSaveFileDialog(descriptor, project)
                .save((VirtualFile) null, baseName + ".md");
        if (wrapper == null) {
            return;
        }
        VirtualFile file = wrapper.getVirtualFile(true);
        if (file == null) {
            statusLabel.setText("导出失败：无法创建文件");
            return;
        }
        boolean[] ok = {false};
        ApplicationManager.getApplication().runWriteAction(() -> {
            try {
                VfsUtil.saveText(file, markdown);
                ok[0] = true;
            } catch (IOException e) {
                ok[0] = false;
            }
        });
        statusLabel.setText(ok[0] ? "已导出 " + file.getName() : "导出失败，请检查目录权限");
    }

    // ---------------------------------------------------------------- 通用

    private void openCurrentInBrowser() {
        Article article = currentArticle();
        if (article == null || article.getUrl().isEmpty()) {
            return;
        }
        BrowserUtil.browse(article.getUrl());
    }

    private void setBusy(boolean busy) {
        Article article = currentArticle();
        prevButton.setEnabled(!busy && index > 0);
        nextButton.setEnabled(!busy);
        commentsButton.setEnabled(!busy && article != null && article.isCommentable());
        orderButton.setEnabled(!busy);
        moreCommentsButton.setEnabled(!busy);
        if (busy) {
            openButton.setEnabled(false);
        } else if (article != null) {
            openButton.setEnabled(!article.getUrl().isEmpty());
        }
    }

    private void notifyWarning(String message) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup(NOTIFICATION_GROUP)
                .createNotification("yuZh", message, NotificationType.WARNING)
                .notify(project);
    }

    public JPanel getContent() {
        return root;
    }

    @Override
    public void dispose() {
        saveBookmark();
        if (bookmarkTimer != null) {
            bookmarkTimer.stop();
        }
        Disposer.dispose(connection);
    }
}
