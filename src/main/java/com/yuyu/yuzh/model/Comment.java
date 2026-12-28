package com.yuyu.yuzh.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一条评论，可能携带若干条二级回复。
 *
 * @author yuyu
 */
public final class Comment {

    private final String author;
    private final String content;
    private final int likeCount;
    private final long createdSeconds;
    private final int replyCount;
    private final List<Comment> replies;

    public Comment(String author, String content, int likeCount, long createdSeconds) {
        this(author, content, likeCount, createdSeconds, 0, Collections.emptyList());
    }

    public Comment(String author, String content, int likeCount, long createdSeconds,
                   int replyCount, List<Comment> replies) {
        this.author = author == null || author.isEmpty() ? "匿名用户" : author;
        this.content = content == null ? "" : content;
        this.likeCount = Math.max(0, likeCount);
        this.createdSeconds = createdSeconds;
        this.replyCount = Math.max(replyCount, replies == null ? 0 : replies.size());
        this.replies = replies == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(replies));
    }

    public String getAuthor() {
        return author;
    }

    public String getContent() {
        return content;
    }

    public int getLikeCount() {
        return likeCount;
    }

    /**
     * 服务端给出的回复总数；可能大于 {@link #getReplies()} 里实际拿到的条数。
     */
    public int getReplyCount() {
        return replyCount;
    }

    /**
     * 已经拿到的二级回复（接口只在部分评论里内联返回）。
     */
    public List<Comment> getReplies() {
        return replies;
    }

    /**
     * 把 Unix 秒转成「刚刚 / x 分钟前 / x 小时前 / x 天前」，超过 30 天显示日期。
     */
    public String relativeTime() {
        if (createdSeconds <= 0) {
            return "";
        }
        long diff = System.currentTimeMillis() / 1000 - createdSeconds;
        if (diff < 60) {
            return "刚刚";
        }
        if (diff < 3600) {
            return (diff / 60) + " 分钟前";
        }
        if (diff < 86400) {
            return (diff / 3600) + " 小时前";
        }
        if (diff < 86400L * 30) {
            return (diff / 86400) + " 天前";
        }
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd");
        return format.format(new java.util.Date(createdSeconds * 1000));
    }
}
