package com.yuyu.yuzh.service;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yuyu.yuzh.model.Article;
import com.yuyu.yuzh.model.Comment;
import com.yuyu.yuzh.model.CommentPage;
import com.yuyu.yuzh.settings.YuZhSettings;
import com.intellij.openapi.diagnostic.Logger;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;

/**
 * 抓取知乎推荐流并把正文转成纯文本。
 *
 * <p>知乎的推荐接口需要登录态，未携带 Cookie 时通常返回错误体或空数据，
 * 这里统一转成带可读提示的 {@link FeedException}，由界面层决定怎么提示用户。</p>
 *
 * @author yuyu
 */
public final class ZhihuFeedService {

    private static final String FEED_URL = "https://www.zhihu.com/api/v3/feed/topstory/recommend";

    /** 评论：网页端当前使用的 v5 接口，匿名可用性较好 */
    private static final String COMMENTS_V5_URL = "https://www.zhihu.com/api/v4/comment_v5";

    /** 评论：老的 v4 接口，作为 v5 不可用时的降级方案 */
    private static final String COMMENTS_LEGACY_URL = "https://www.zhihu.com/api/v4";

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/122.0 Safari/537.36";

    private static final int TIMEOUT_MILLIS = 10_000;

    private static final int DEFAULT_LIMIT = 10;

    /** 一次拉多少条评论 */
    private static final int COMMENTS_PAGE_SIZE = 20;

    /** 两次真实请求之间的最小间隔，避免连点翻页触发风控 */
    private static final long MIN_REQUEST_INTERVAL_MILLIS = 700;

    /** 单个请求最多尝试几次（含首次） */
    private static final int MAX_ATTEMPTS = 3;

    /** 重试退避基数，每次失败按 attempt 倍数递增 */
    private static final long RETRY_BASE_DELAY_MILLIS = 700;

    private static final Object THROTTLE_LOCK = new Object();

    /** 排查用日志，出问题时在 Help → Show Log in Explorer 里搜 yuZh */
    private static final Logger LOG = Logger.getInstance("com.yuyu.yuzh");

    /** 下一次允许发起请求的时间戳，用节流而不是排队，预取与翻页互不阻塞 */
    private static long nextAllowedRequestAt;

    private static final Set<String> BLOCK_TAGS = new HashSet<>(Arrays.asList(
            "p", "div", "section", "article", "blockquote", "pre",
            "figure", "figcaption", "h1", "h2", "h3", "h4", "h5", "h6",
            "ul", "ol", "li", "table"));

    /** 私有区字符，用来在文本归一化过程中暂存换行，最后再还原成 \n（jsoup 的 text() 会吞掉空白） */
    private static final String LINE_BREAK_MARKER = "\uE000";

    private ZhihuFeedService() {
    }

    /**
     * 拉取一批推荐内容。
     *
     * @return 去重后的内容列表，可能为空（接口无数据）但不会是 null
     * @throws FeedException 网络失败、返回体异常、未登录等可预期的错误
     */
    public static List<Article> fetchRecommend() throws FeedException {
        return fetchRecommend(DEFAULT_LIMIT);
    }

    public static List<Article> fetchRecommend(int limit) throws FeedException {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("limit", String.valueOf(limit));
        params.put("desktop", "true");
        String body = requestJson(FEED_URL, "https://www.zhihu.com/",
                "请登录知乎网页后把 Cookie 填到「设置 → Tools → yuZh」里", params);
        return parse(body);
    }

    /**
     * 统一的请求出口：请求之间留最小间隔、失败按次数退避重试。
     *
     * <p>知乎对高频匿名请求比较敏感，连续翻页时很容易被限流，
     * 所以这里把节流和重试收在一处，界面上不需要关心。</p>
     *
     * @param forbiddenHint 401/403 时拼进提示语的补充说明
     */
    private static String requestJson(String url, String referer, String forbiddenHint,
                                      Map<String, Object> params) throws FeedException {
        String cookie = YuZhSettings.getInstance().getCookie();
        FeedException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            throttle();
            try (HttpResponse response = HttpRequest.get(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", referer)
                    .header("Accept", "application/json, text/plain, */*")
                    .cookie(cookie == null ? "" : cookie.trim())
                    .form(params)
                    .timeout(TIMEOUT_MILLIS)
                    .execute()) {

                int status = response.getStatus();
                if (status == 401 || status == 403) {
                    // 登录态问题重试也没用，直接上抛，调用方可以据此决定要不要换接口
                    throw new AuthException("知乎拒绝了这次请求（HTTP " + status + "），" + forbiddenHint);
                }
                if (status == 429 || status >= 500) {
                    lastError = new FeedException("知乎限流或服务异常（HTTP " + status + "），已重试 "
                            + attempt + " 次仍失败，请稍后再试");
                    sleepBeforeRetry(attempt);
                    continue;
                }
                if (!response.isOk()) {
                    throw new FeedException("请求知乎失败，HTTP " + status);
                }
                return response.body();
            } catch (FeedException e) {
                throw e;
            } catch (Exception e) {
                lastError = new FeedException("网络异常：" + e.getMessage(), e);
                sleepBeforeRetry(attempt);
            }
        }
        throw lastError == null ? new FeedException("请求知乎失败，请稍后再试") : lastError;
    }

    /**
     * 保证两次真实请求之间至少间隔 {@link #MIN_REQUEST_INTERVAL_MILLIS}，
     * 预取和用户翻页撞在一起时也不会瞬间打出两个请求。
     */
    private static void throttle() {
        long wait;
        synchronized (THROTTLE_LOCK) {
            long now = System.currentTimeMillis();
            wait = nextAllowedRequestAt - now;
            nextAllowedRequestAt = Math.max(now, nextAllowedRequestAt) + MIN_REQUEST_INTERVAL_MILLIS;
        }
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BASE_DELAY_MILLIS * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static List<Article> parse(String body) throws FeedException {
        if (body == null || body.trim().isEmpty()) {
            throw new FeedException("知乎返回了空响应，通常是未登录或接口已变更");
        }

        JSONObject root;
        try {
            root = JSONUtil.parseObj(body);
        } catch (Exception e) {
            // 未登录时接口可能直接返回登录页的 HTML
            throw new FeedException("返回内容不是 JSON，请检查 Cookie 是否有效", e);
        }

        if (root.containsKey("error")) {
            String message = root.getJSONObject("error") == null
                    ? String.valueOf(root.get("error"))
                    : root.getJSONObject("error").getStr("message", "未知错误");
            throw new FeedException("知乎返回错误：" + message);
        }

        JSONArray data = root.getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw new FeedException("没有取到内容，请确认 Cookie 有效后重试");
        }

        Map<String, Article> result = new LinkedHashMap<>();
        for (Object item : data) {
            Article article = toArticle(item);
            if (article != null && !article.getContent().isEmpty()) {
                result.putIfAbsent(article.key(), article);
            }
        }
        return new ArrayList<>(result.values());
    }

    /**
     * 拉取某条内容的评论。
     *
     * @param offset 从第几条开始，首次传 0
     */
    public static CommentPage fetchComments(Article article, int offset) throws FeedException {
        return fetchComments(article, offset, false);
    }

    /**
     * 拉取某条内容的评论。
     *
     * @param offset 从第几条开始，首次传 0
     * @param byHot  true 表示按热度排序，false 表示按时间排序
     */
    public static CommentPage fetchComments(Article article, int offset, boolean byHot) throws FeedException {
        if (article == null || !article.isCommentable()) {
            throw new FeedException("这条内容没有可用的评论区");
        }

        String referer = article.getUrl().isEmpty() ? "https://www.zhihu.com/" : article.getUrl();
        String hint = "请在「设置 → Tools → yuZh」里填写知乎 Cookie";

        // v5 的 root_comment 是网页端当前在用的接口，匿名访问的可用性明显好于老的 v4
        Map<String, Object> v5Params = new LinkedHashMap<>();
        v5Params.put("limit", String.valueOf(COMMENTS_PAGE_SIZE));
        v5Params.put("offset", String.valueOf(Math.max(0, offset)));
        v5Params.put("order_by", byHot ? "score" : "ts");
        try {
            String body = requestJson(COMMENTS_V5_URL + "/" + article.getKind() + "/"
                    + article.getTargetId() + "/root_comment", referer, hint, v5Params);
            CommentPage page = parseComments(body, offset);
            // v5 对部分内容会返回 200 + 空 data，而 counts.total_counts 仍是真实值
            // （实测同一篇回答：v5 返回 0 条，v4 正常返回 20 条）。这种"假成功"不抛异常，
            // 只靠 catch 永远不会降级，必须在这里主动判断。
            if (page.getComments().isEmpty() && page.getTotal() != 0) {
                LOG.warn("yuZh: comment_v5 返回 0 条但服务端 total=" + page.getTotal()
                        + "，降级 v4，target=" + article.getKind() + "/" + article.getTargetId());
                return fetchLegacyComments(article, offset, byHot, referer, hint);
            }
            return page;
        } catch (AuthException e) {
            throw e;
        } catch (FeedException v5Failure) {
            // 老接口兜底：v5 变更或对某些内容类型不支持时还能降级
            LOG.warn("yuZh: comment_v5 失败，降级 v4，原因=" + v5Failure.getMessage());
            return fetchLegacyComments(article, offset, byHot, referer, hint);
        }
    }

    /**
     * 老版 v4 评论接口。v5 返回空或抛错时都会走到这里，字段略少但覆盖更稳。
     */
    private static CommentPage fetchLegacyComments(Article article, int offset, boolean byHot,
                                                   String referer, String hint) throws FeedException {
        Map<String, Object> legacyParams = new LinkedHashMap<>();
        legacyParams.put("limit", String.valueOf(COMMENTS_PAGE_SIZE));
        legacyParams.put("offset", String.valueOf(Math.max(0, offset)));
        legacyParams.put("order", byHot ? "hot" : "normal");
        String url = COMMENTS_LEGACY_URL + "/" + article.getKind() + "/"
                + article.getTargetId() + "/comments";
        String body = requestJson(url, referer, hint, legacyParams);
        CommentPage page = parseComments(body, offset);
        if (page.getComments().isEmpty()) {
            LOG.info("yuZh: v4 仍返回 0 条评论，total=" + page.getTotal() + "，url=" + url);
        }
        return page;
    }

    /**
     * 解析评论列表。抽成独立方法，方便不依赖网络做验证。
     */
    static CommentPage parseComments(String body, int offset) throws FeedException {
        if (body == null || body.trim().isEmpty()) {
            throw new FeedException("评论接口返回空响应，请检查 Cookie 是否有效");
        }

        JSONObject root;
        try {
            root = JSONUtil.parseObj(body);
        } catch (Exception e) {
            throw new FeedException("评论接口返回的不是 JSON，可能被风控拦截，稍后重试", e);
        }

        if (root.containsKey("error")) {
            JSONObject error = root.getJSONObject("error");
            String message = error == null ? String.valueOf(root.get("error")) : error.getStr("message", "未知错误");
            throw new FeedException("知乎返回错误：" + message);
        }

        List<Comment> comments = new ArrayList<>();
        JSONArray data = root.getJSONArray("data");
        if (data != null) {
            for (Object raw : data) {
                if (!(raw instanceof JSONObject)) {
                    continue;
                }
                Comment comment = toComment((JSONObject) raw);
                if (comment != null) {
                    comments.add(comment);
                }
            }
        }

        JSONObject paging = root.getJSONObject("paging");
        boolean isEnd = paging == null || paging.getBool("is_end", true);
        boolean hasMore = !isEnd && !comments.isEmpty();
        int total = Article.UNKNOWN;
        JSONObject counts = root.getJSONObject("counts");
        if (counts != null) {
            total = counts.getInt("total_counts", Article.UNKNOWN);
        }
        if (total < 0 && paging != null) {
            total = paging.getInt("totals", Article.UNKNOWN);
        }
        return new CommentPage(comments, hasMore, offset + comments.size(), total);
    }

    /**
     * 单条评论解析成模型；纯图片、纯表情这类转换后没有文字的评论直接跳过。
     */
    private static Comment toComment(JSONObject item) {
        JSONObject author = item.getJSONObject("author");
        String authorName = author == null ? "" : author.getStr("name", "");
        String text = htmlToText(item.getStr("content", ""));
        if (text.isEmpty()) {
            return null;
        }
        // 主评论用 like_count，部分接口只给 voteup_count，两个都兜一下
        int likes = item.getInt("like_count", item.getInt("voteup_count", 0));
        long created = item.getLong("created_time", 0L);
        int replyCount = item.getInt("child_comment_count", item.getInt("reply_count", 0));

        List<Comment> replies = new ArrayList<>();
        JSONArray children = item.getJSONArray("child_comments");
        if (children != null) {
            for (Object rawChild : children) {
                if (rawChild instanceof JSONObject) {
                    Comment reply = toComment((JSONObject) rawChild);
                    if (reply != null) {
                        replies.add(reply);
                    }
                }
            }
        }
        return new Comment(authorName, text, likes, created, Math.max(replyCount, replies.size()), replies);
    }

    /**
     * 单条内容解析失败只跳过这一条，不影响整批——推荐流里混着回答、文章、视频、广告，
     * 结构各不相同，这里对每种情况都做兜底。
     */
    private static Article toArticle(Object raw) {
        if (!(raw instanceof JSONObject)) {
            return null;
        }
        JSONObject item = (JSONObject) raw;
        JSONObject target = item.getJSONObject("target");
        if (target == null) {
            return null;
        }

        JSONObject question = target.getJSONObject("question");
        JSONObject author = target.getJSONObject("author");
        String authorName = author == null ? "" : author.getStr("name", "");

        String title;
        String url;
        String kind;
        String targetId;
        if (question != null) {
            String questionId = question.getStr("id");
            String answerId = target.getStr("id");
            if (questionId == null || answerId == null) {
                return null;
            }
            title = question.getStr("title", "");
            url = "https://www.zhihu.com/question/" + questionId + "/answer/" + answerId;
            kind = "answers";
            targetId = answerId;
        } else {
            // 文章、视频、专栏等：没有 question 字段，用自身的 title 和 url
            title = target.getStr("title", "");
            String id = target.getStr("id", "");
            url = target.getStr("url", "");
            if (url.isEmpty()) {
                String type = target.getStr("type", "article");
                url = id.isEmpty() ? "" : "https://www.zhihu.com/" + type + "/" + id;
            }
            if (title.isEmpty()) {
                return null;
            }
            // 只有原创文章这类资源有评论接口，其余（视频、广告、想法）不保证，直接不支持
            kind = "article".equals(target.getStr("type")) ? "articles" : "";
            targetId = kind.isEmpty() ? "" : id;
        }

        String content = htmlToText(target.getStr("content", ""));
        int voteUp = target.getInt("voteup_count", Article.UNKNOWN);
        int commentCount = target.getInt("comment_count", Article.UNKNOWN);
        return new Article(title, url, authorName, content, kind, targetId, voteUp, commentCount);
    }

    /**
     * 知乎正文是 HTML 片段，用 XML 解析器处理会直接抛异常，这里换成 jsoup。
     */
    public static String htmlToText(String html) {
        if (html == null || html.trim().isEmpty()) {
            return "";
        }
        Document doc = Jsoup.parse(html);
        doc.select("script, style").remove();
        doc.select("img").forEach(img -> {
            String alt = img.attr("alt").trim();
            img.replaceWith(new TextNode(alt.isEmpty() ? "[图片]" : "[图片：" + alt + "]"));
        });
        // <br/> 本身不产生文本，换成可见占位符，避免整段被压成一行
        doc.select("br").forEach(br -> br.replaceWith(new TextNode(LINE_BREAK_MARKER)));

        StringBuilder sb = new StringBuilder();
        appendBlocks(doc.body(), sb);

        String text = sb.toString().isEmpty() ? doc.body().text() : sb.toString();
        text = text.replace(LINE_BREAK_MARKER, "\n");
        text = text.replaceAll("[\\u200B-\\u200D\\uFEFF]", "");
        text = text.replaceAll("[ \\t]+\\n", "\n");
        text = text.replaceAll("\\n{3,}", "\n\n");
        return text.trim();
    }

    /**
     * 逐个子节点处理，而不是只看 children()——否则「写得好<a>@张三</a>」这种
     * 「裸文本 + 行内标签」的段落会把裸文本丢掉。
     */
    private static void appendBlocks(Element parent, StringBuilder sb) {
        StringBuilder inlineRun = new StringBuilder();
        for (Node node : parent.childNodes()) {
            if (node instanceof TextNode) {
                String text = ((TextNode) node).text();
                if (!text.trim().isEmpty()) {
                    inlineRun.append(text);
                }
                continue;
            }
            if (!(node instanceof Element)) {
                continue;
            }
            Element element = (Element) node;
            if (BLOCK_TAGS.contains(element.tagName())) {
                flushInlineRun(inlineRun, sb);
                appendBlock(element, sb);
            } else {
                // 行内元素（a / b / span，以及已替换成文字的 img）跟在当前段落里
                inlineRun.append(element.text());
            }
        }
        flushInlineRun(inlineRun, sb);
    }

    private static void flushInlineRun(StringBuilder inlineRun, StringBuilder sb) {
        String text = inlineRun.toString().trim();
        inlineRun.setLength(0);
        if (!text.isEmpty()) {
            sb.append(text).append("\n\n");
        }
    }

    private static void appendBlock(Element child, StringBuilder sb) {
        switch (child.tagName()) {
            case "p":
            case "blockquote":
            case "pre":
            case "figcaption":
            case "table":
                appendParagraph(child.text(), sb);
                break;
            case "h1":
            case "h2":
            case "h3":
            case "h4":
            case "h5":
            case "h6":
                sb.append("【").append(child.text()).append("】\n\n");
                break;
            case "ul":
            case "ol":
                for (Element li : child.children()) {
                    sb.append("· ").append(li.text()).append('\n');
                }
                sb.append('\n');
                break;
            case "figure":
                // img 已被换成文字占位符，figure 自身的 text() 就是图注
                String figureText = child.text();
                if (!figureText.isEmpty()) {
                    appendParagraph(figureText, sb);
                } else {
                    appendBlocks(child, sb);
                }
                break;
            default:
                // div / section / article 等容器：继续往里拆，内部裸文本也会被收集
                appendBlocks(child, sb);
                break;
        }
    }

    private static void appendParagraph(String text, StringBuilder sb) {
        String trimmed = text == null ? "" : text.trim();
        if (!trimmed.isEmpty()) {
            sb.append(trimmed).append("\n\n");
        }
    }

    /**
     * 登录态不足（401 / 403）。单独一类，方便调用方判断「换接口也没用」。
     */
    public static class AuthException extends FeedException {

        private static final long serialVersionUID = 1L;

        public AuthException(String message) {
            super(message);
        }
    }

    /**
     * 抓取过程中可预期的失败，message 直接面向用户展示。
     */
    public static class FeedException extends Exception {

        private static final long serialVersionUID = 1L;

        public FeedException(String message) {
            super(message);
        }

        public FeedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
