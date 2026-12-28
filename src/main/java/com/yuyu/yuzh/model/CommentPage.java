package com.yuyu.yuzh.model;

import java.util.Collections;
import java.util.List;

/**
 * 一次评论请求的结果。
 *
 * @author yuyu
 */
public final class CommentPage {

    private final List<Comment> comments;
    private final boolean hasMore;
    private final int nextOffset;
    private final int total;

    public CommentPage(List<Comment> comments, boolean hasMore, int nextOffset) {
        this(comments, hasMore, nextOffset, Article.UNKNOWN);
    }

    public CommentPage(List<Comment> comments, boolean hasMore, int nextOffset, int total) {
        this.comments = comments == null ? Collections.emptyList() : comments;
        this.hasMore = hasMore;
        this.nextOffset = nextOffset;
        this.total = total;
    }

    public List<Comment> getComments() {
        return comments;
    }

    public boolean hasMore() {
        return hasMore;
    }

    public int getNextOffset() {
        return nextOffset;
    }

    /**
     * 该内容下的评论总数，{@link Article#UNKNOWN} 表示接口没给。
     */
    public int getTotal() {
        return total;
    }
}
