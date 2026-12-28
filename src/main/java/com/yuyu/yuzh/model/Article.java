package com.yuyu.yuzh.model;

import java.util.Objects;

/**
 * 一条知乎内容（回答、文章或视频），已把 HTML 正文转成纯文本。
 *
 * <p>{@code kind} + {@code targetId} 用于拼评论接口地址：
 * 回答是 {@code answers/{id}}，文章是 {@code articles/{id}}。</p>
 *
 * <p>赞同数、评论数在接口缺字段时记为 {@link #UNKNOWN}，界面据此决定是否展示，
 * 避免把「拿不到」显示成「0 赞」。</p>
 *
 * @author yuyu
 */
public final class Article {

    /** 接口没有给出计数时的占位值 */
    public static final int UNKNOWN = -1;

    private final String title;
    private final String url;
    private final String author;
    private final String content;
    private final String kind;
    private final String targetId;
    private final int voteUpCount;
    private final int commentCount;

    public Article(String title, String url, String author, String content, String kind, String targetId) {
        this(title, url, author, content, kind, targetId, UNKNOWN, UNKNOWN);
    }

    public Article(String title, String url, String author, String content,
                   String kind, String targetId, int voteUpCount, int commentCount) {
        this.title = title == null ? "" : title;
        this.url = url == null ? "" : url;
        this.author = author == null ? "" : author;
        this.content = content == null ? "" : content;
        this.kind = kind == null ? "" : kind;
        this.targetId = targetId == null ? "" : targetId;
        this.voteUpCount = voteUpCount;
        this.commentCount = commentCount;
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }

    public String getAuthor() {
        return author;
    }

    public String getContent() {
        return content;
    }

    /**
     * 评论接口的资源类型：answers / articles，空串表示不支持评论。
     */
    public String getKind() {
        return kind;
    }

    public String getTargetId() {
        return targetId;
    }

    /**
     * 赞同数，{@link #UNKNOWN} 表示接口没给。
     */
    public int getVoteUpCount() {
        return voteUpCount;
    }

    /**
     * 评论数，{@link #UNKNOWN} 表示接口没给。
     */
    public int getCommentCount() {
        return commentCount;
    }

    public boolean isCommentable() {
        return !kind.isEmpty() && !targetId.isEmpty();
    }

    /**
     * 去重用的唯一标识：优先用链接，链接缺失时退化为标题。
     */
    public String key() {
        return url.isEmpty() ? title : url;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Article)) {
            return false;
        }
        return Objects.equals(key(), ((Article) o).key());
    }

    @Override
    public int hashCode() {
        return Objects.hash(key());
    }

    @Override
    public String toString() {
        return title + "\t" + url;
    }
}
