package com.yuyu.yuzh.settings;

import com.yuyu.yuzh.model.Article;

/**
 * 阅读位置书签：记下最后一条读到的内容以及阅读进度。
 *
 * <p>内容本身随书签一起保存，所以重新打开工具窗口时不需要再发一次请求，
 * 直接把上次看到的那篇恢复出来，再按 D 才继续往下拉新内容。</p>
 *
 * @author yuyu
 */
public final class Bookmark {

    private String title = "";
    private String url = "";
    private String author = "";
    private String content = "";
    private String kind = "";
    private String targetId = "";
    private int voteUpCount = Article.UNKNOWN;
    private int commentCount = Article.UNKNOWN;

    /** 滚动位置占可滚动高度的比例，窗口宽度变化后也能回到大致同一行 */
    private double scrollRatio;

    /** 保存时间，供界面判断书签是否还值得展示 */
    private long savedAt;

    public Bookmark() {
    }

    public static Bookmark of(Article article, double scrollRatio) {
        Bookmark bookmark = new Bookmark();
        bookmark.title = article.getTitle();
        bookmark.url = article.getUrl();
        bookmark.author = article.getAuthor();
        bookmark.content = article.getContent();
        bookmark.kind = article.getKind();
        bookmark.targetId = article.getTargetId();
        bookmark.voteUpCount = article.getVoteUpCount();
        bookmark.commentCount = article.getCommentCount();
        bookmark.scrollRatio = Math.max(0d, Math.min(1d, scrollRatio));
        bookmark.savedAt = System.currentTimeMillis();
        return bookmark;
    }

    /**
     * 书签里是否存着实实在在的内容。
     */
    public boolean isValid() {
        return !content.trim().isEmpty() && !(title.trim().isEmpty() && url.trim().isEmpty());
    }

    public Article toArticle() {
        return new Article(title, url, author, content, kind, targetId, voteUpCount, commentCount);
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url == null ? "" : url;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author == null ? "" : author;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content == null ? "" : content;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind == null ? "" : kind;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId == null ? "" : targetId;
    }

    public int getVoteUpCount() {
        return voteUpCount;
    }

    public void setVoteUpCount(int voteUpCount) {
        this.voteUpCount = voteUpCount;
    }

    public int getCommentCount() {
        return commentCount;
    }

    public void setCommentCount(int commentCount) {
        this.commentCount = commentCount;
    }

    public double getScrollRatio() {
        return scrollRatio;
    }

    public void setScrollRatio(double scrollRatio) {
        this.scrollRatio = scrollRatio;
    }

    public long getSavedAt() {
        return savedAt;
    }

    public void setSavedAt(long savedAt) {
        this.savedAt = savedAt;
    }
}
