package com.yuyu.yuzh.ui;

import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import com.yuyu.yuzh.model.Article;
import com.yuyu.yuzh.model.Comment;
import com.yuyu.yuzh.model.CommentPage;

import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * 把一条内容或一组评论渲染成带层级的富文本。
 *
 * <p>正文原来是整段纯文本塞进 JTextArea，标题、正文、评论混成一片，
 * 这里改成按「标题 / 小标题 / 段落 / 列表 / 评论头 / 回复」分别给样式，
 * 字号、行距、段落间距都从设置里取，颜色跟随 IDE 主题。</p>
 *
 * @author yuyu
 */
final class StyledContent {

    private static final String STYLE_NAMESPACE = "yuZh";

    private StyledContent() {
    }

    /**
     * 排版参数：字号（pt）、行距倍数，颜色按当前 IDE 主题取。
     */
    record Theme(int fontSize, double lineSpacing) {
    }

    private record Styles(Style meta, Style body, Style heading, Style bullet,
                          Style commentAuthor, Style commentBody, Style replyAuthor, Style replyBody) {
    }

    // ------------------------------------------------------------- 正文

    /**
     * 只渲染正文：标题与作者、赞同数由面板顶部的常驻头部负责，正文区专心排版内容。
     */
    static void renderArticle(StyledDocument doc, Article article, Theme theme) {
        reset(doc);
        Styles styles = build(doc, theme);
        renderBody(doc, article.getContent(), styles);
    }

    /**
     * 头部展示的作者与计数，例如「作者 yuyu   ·   赞同 1.2 万   ·   评论 34」。
     */
    static String articleMeta(Article article) {
        List<String> parts = new ArrayList<>();
        if (!article.getAuthor().isEmpty()) {
            parts.add("作者 " + article.getAuthor());
        }
        if (article.getVoteUpCount() >= 0) {
            parts.add("赞同 " + formatCount(article.getVoteUpCount()));
        }
        if (article.getCommentCount() >= 0) {
            parts.add("评论 " + formatCount(article.getCommentCount()));
        }
        return String.join("   ·   ", parts);
    }

    /**
     * 正文按行重排：标题行、列表行、普通段落各自一种样式，空行只作为段落分隔不额外占位。
     */
    private static void renderBody(StyledDocument doc, String content, Styles styles) {
        if (content.trim().isEmpty()) {
            para(doc, "这条内容没有正文，可能只有图片或视频。", styles.meta());
            return;
        }
        for (String rawLine : content.split("\n")) {
            String line = rawLine.strip();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("【") && line.endsWith("】") && line.length() > 2) {
                para(doc, line.substring(1, line.length() - 1), styles.heading());
            } else if (line.startsWith("· ")) {
                para(doc, "•  " + line.substring(2), styles.bullet());
            } else if (line.startsWith("[图片")) {
                para(doc, line, styles.meta());
            } else {
                para(doc, line, styles.body());
            }
        }
    }

    // ------------------------------------------------------------- 评论

    static void renderComments(StyledDocument doc, Article article, List<Comment> comments,
                               CommentPage lastPage, boolean byHot, Theme theme) {
        reset(doc);
        Styles styles = build(doc, theme);

        List<String> header = new ArrayList<>();
        header.add("评论");
        if (lastPage != null && lastPage.getTotal() > 0) {
            header.add("共 " + formatCount(lastPage.getTotal()) + " 条");
        }
        header.add(byHot ? "按热度排序" : "按时间排序");
        header.add(article.getVoteUpCount() >= 0 ? "原文赞同 " + formatCount(article.getVoteUpCount()) : "");
        header.removeIf(String::isEmpty);
        para(doc, String.join("   ·   ", header), styles.meta());

        if (comments.isEmpty()) {
            para(doc, "还没有拿到评论。知乎评论区对未登录访问限制较严，可以在设置里补上 Cookie 再看。", styles.body());
            return;
        }
        for (Comment comment : comments) {
            renderComment(doc, comment, styles, 0);
        }
    }

    private static void renderComment(StyledDocument doc, Comment comment, Styles styles, int depth) {
        String time = comment.relativeTime();
        Style lineStyle = depth == 0 ? styles.commentAuthor() : styles.replyAuthor();
        Style bodyStyle = depth == 0 ? styles.commentBody() : styles.replyBody();

        int paragraphStart = doc.getLength();
        insert(doc, comment.getAuthor(), lineStyle);
        StringBuilder tail = new StringBuilder();
        if (!time.isEmpty()) {
            tail.append("   ·   ").append(time);
        }
        tail.append("   ·   ").append(comment.getLikeCount()).append(" 赞");
        insert(doc, tail.toString(), styles.meta());
        newline(doc, lineStyle);
        applyParagraph(doc, paragraphStart, doc.getLength() - paragraphStart, lineStyle);

        for (String line : comment.getContent().split("\n")) {
            String text = line.strip();
            if (!text.isEmpty()) {
                para(doc, text, bodyStyle);
            }
        }

        List<Comment> replies = comment.getReplies();
        for (Comment reply : replies) {
            renderComment(doc, reply, styles, depth + 1);
        }
        int hidden = comment.getReplyCount() - replies.size();
        if (hidden > 0) {
            para(doc, "还有 " + hidden + " 条回复，可在浏览器中查看", styles.meta());
        }
    }

    // ------------------------------------------------------------- 样式

    private static Styles build(StyledDocument doc, Theme theme) {
        Color foreground = UIUtil.getLabelForeground();
        Color muted = UIUtil.getContextHelpForeground();
        float spacing = (float) Math.max(0d, theme.lineSpacing() - 1d);

        Style base = doc.addStyle(STYLE_NAMESPACE + ".base", null);
        StyleConstants.setFontFamily(base, UIUtil.getLabelFont().getFamily());
        StyleConstants.setFontSize(base, theme.fontSize());
        StyleConstants.setForeground(base, foreground);
        StyleConstants.setLineSpacing(base, spacing);

        Style meta = child(doc, base, "meta");
        StyleConstants.setForeground(meta, muted);
        StyleConstants.setFontSize(meta, Math.max(10, theme.fontSize() - 2));
        StyleConstants.setSpaceBelow(meta, 12f);

        Style body = child(doc, base, "body");
        StyleConstants.setSpaceBelow(body, 10f);

        Style heading = child(doc, base, "heading");
        StyleConstants.setBold(heading, true);
        StyleConstants.setFontSize(heading, theme.fontSize() + 1);
        StyleConstants.setSpaceAbove(heading, 16f);
        StyleConstants.setSpaceBelow(heading, 6f);

        Style bullet = child(doc, base, "bullet");
        StyleConstants.setLeftIndent(bullet, JBUI.scale(16));
        StyleConstants.setFirstLineIndent(bullet, -JBUI.scale(16));
        StyleConstants.setSpaceBelow(bullet, 3f);

        Style commentAuthor = child(doc, base, "commentAuthor");
        StyleConstants.setBold(commentAuthor, true);
        StyleConstants.setSpaceAbove(commentAuthor, 18f);
        StyleConstants.setSpaceBelow(commentAuthor, 2f);

        Style commentBody = child(doc, base, "commentBody");
        StyleConstants.setLeftIndent(commentBody, JBUI.scale(12));
        StyleConstants.setSpaceBelow(commentBody, 8f);

        Style replyAuthor = child(doc, base, "replyAuthor");
        StyleConstants.setFontSize(replyAuthor, Math.max(10, theme.fontSize() - 2));
        StyleConstants.setLeftIndent(replyAuthor, JBUI.scale(26));
        StyleConstants.setSpaceAbove(replyAuthor, 12f);

        Style replyBody = child(doc, base, "replyBody");
        StyleConstants.setLeftIndent(replyBody, JBUI.scale(26));
        StyleConstants.setFontSize(replyBody, Math.max(10, theme.fontSize() - 1));
        StyleConstants.setSpaceBelow(replyBody, 4f);

        return new Styles(meta, body, heading, bullet,
                commentAuthor, commentBody, replyAuthor, replyBody);
    }

    private static Style child(StyledDocument doc, Style parent, String name) {
        Style style = doc.addStyle(STYLE_NAMESPACE + "." + name, parent);
        // 派生样式会继承父级属性，布尔值要显式关掉，否则会跟着父级变粗
        StyleConstants.setBold(style, false);
        StyleConstants.setItalic(style, false);
        StyleConstants.setLineSpacing(style, parent == null ? 0f : getLineSpacing(parent));
        return style;
    }

    private static float getLineSpacing(Style style) {
        Object value = style.getAttribute(StyleConstants.LineSpacing);
        return value instanceof Number ? ((Number) value).floatValue() : 0f;
    }

    // ------------------------------------------------------------- 工具

    static String formatCount(int count) {
        if (count < 0) {
            return "未知";
        }
        if (count < 10000) {
            return String.valueOf(count);
        }
        double wan = count / 10000d;
        return String.format(java.util.Locale.ROOT, "%.1f 万", wan);
    }

    private static void reset(StyledDocument doc) {
        try {
            doc.remove(0, doc.getLength());
        } catch (BadLocationException ignored) {
            // 空文档没有可删内容
        }
    }

    /**
     * 清空正文区，用于「还没有内容」的初始状态。
     */
    static void clear(StyledDocument doc) {
        reset(doc);
    }

    private static void para(StyledDocument doc, String text, Style style) {
        int start = doc.getLength();
        insert(doc, text, style);
        newline(doc, style);
        applyParagraph(doc, start, doc.getLength() - start, style);
    }

    /**
     * 段落级的属性（缩进、段前段后间距）不会从字符样式自动继承，
     * 必须对段落区间显式设置一次，否则正文会重新挤成一坨。
     */
    private static void applyParagraph(StyledDocument doc, int start, int length, Style style) {
        if (length <= 0) {
            return;
        }
        doc.setParagraphAttributes(start, length, style, false);
    }

    private static void insert(StyledDocument doc, String text, Style style) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            doc.insertString(doc.getLength(), text, style);
        } catch (BadLocationException ignored) {
            // 只会发生在文档被并发修改时，忽略即可
        }
    }

    private static void newline(StyledDocument doc, Style style) {
        try {
            doc.insertString(doc.getLength(), "\n", style);
        } catch (BadLocationException ignored) {
            // 同上
        }
    }
}
