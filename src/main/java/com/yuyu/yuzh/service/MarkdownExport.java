package com.yuyu.yuzh.service;

import com.yuyu.yuzh.model.Article;
import com.yuyu.yuzh.model.Comment;
import com.yuyu.yuzh.model.CommentPage;

import java.util.List;

/**
 * 把当前看到的内容导出成 Markdown，方便存档或贴到笔记里。
 *
 * @author yuyu
 */
public final class MarkdownExport {

    private MarkdownExport() {
    }

    public static String article(Article article) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(article.getTitle()).append("\n\n");
        sb.append("> ");
        if (!article.getAuthor().isEmpty()) {
            sb.append("作者 ").append(article.getAuthor()).append("  ");
        }
        if (article.getVoteUpCount() >= 0) {
            sb.append("· 赞同 ").append(article.getVoteUpCount()).append("  ");
        }
        if (article.getCommentCount() >= 0) {
            sb.append("· 评论 ").append(article.getCommentCount()).append("  ");
        }
        sb.append("\n");
        if (!article.getUrl().isEmpty()) {
            sb.append("> 原文：").append(article.getUrl()).append("\n");
        }
        sb.append("\n");

        for (String line : article.getContent().split("\n")) {
            String text = line.strip();
            if (text.isEmpty()) {
                sb.append("\n");
            } else if (text.startsWith("【") && text.endsWith("】") && text.length() > 2) {
                sb.append("## ").append(text, 1, text.length() - 1).append("\n\n");
            } else if (text.startsWith("· ")) {
                sb.append("- ").append(text.substring(2)).append("\n");
            } else {
                sb.append(text).append("\n\n");
            }
        }
        return sb.toString().replaceAll("\n{3,}", "\n\n").trim() + "\n";
    }

    public static String comments(Article article, List<Comment> comments, CommentPage lastPage, boolean byHot) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 评论：").append(article.getTitle()).append("\n\n");
        if (!article.getUrl().isEmpty()) {
            sb.append("> 原文：").append(article.getUrl()).append("\n");
        }
        sb.append("> 排序：").append(byHot ? "按热度" : "按时间");
        if (lastPage != null && lastPage.getTotal() > 0) {
            sb.append("   ·   共 ").append(lastPage.getTotal()).append(" 条");
        }
        sb.append("\n\n");

        for (Comment comment : comments) {
            appendComment(sb, comment, 0);
        }
        return sb.toString().trim() + "\n";
    }

    private static void appendComment(StringBuilder sb, Comment comment, int depth) {
        String indent = depth == 0 ? "" : "    ".repeat(depth);
        sb.append(indent).append("**").append(comment.getAuthor()).append("**");
        String time = comment.relativeTime();
        if (!time.isEmpty()) {
            sb.append(" · ").append(time);
        }
        sb.append(" · ").append(comment.getLikeCount()).append(" 赞\n\n");
        for (String line : comment.getContent().split("\n")) {
            String text = line.strip();
            if (!text.isEmpty()) {
                sb.append(indent).append(text).append("\n\n");
            }
        }
        for (Comment reply : comment.getReplies()) {
            appendComment(sb, reply, depth + 1);
        }
    }

    /**
     * 用标题生成一个安全的文件名，去掉路径分隔符等非法字符。
     */
    public static String suggestedFileName(Article article) {
        String base = article.getTitle().isEmpty() ? "zhihu" : article.getTitle();
        base = base.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").strip();
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        return base.isEmpty() ? "zhihu" : base;
    }
}
