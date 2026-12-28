package com.yuyu.yuzh.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 插件设置：字号、行距、知乎 Cookie，以及阅读位置书签。
 *
 * <p>注意 {@code @Storage} 的文件名不能再叫 plugin.xml——会跟 META-INF/plugin.xml 混淆。</p>
 *
 * @author yuyu
 */
@State(name = "YuZhSettings", storages = @Storage("yuZh.xml"))
public final class YuZhSettings implements PersistentStateComponent<YuZhSettings> {

    public static final int MIN_FONT_SIZE = 10;
    public static final int MAX_FONT_SIZE = 40;
    public static final int DEFAULT_FONT_SIZE = 16;

    public static final double MIN_LINE_SPACING = 1.0d;
    public static final double MAX_LINE_SPACING = 2.2d;
    public static final double DEFAULT_LINE_SPACING = 1.35d;

    private int fontSize = DEFAULT_FONT_SIZE;

    /** 行距倍数，1.0 为紧凑排版，越大越松 */
    private double lineSpacing = DEFAULT_LINE_SPACING;

    private String cookie = "";

    /** 上次读到的内容与进度，用来在重开工具窗口时接着看 */
    private Bookmark bookmark = new Bookmark();

    public static YuZhSettings getInstance() {
        return ApplicationManager.getApplication().getService(YuZhSettings.class);
    }

    public int getFontSize() {
        return fontSize;
    }

    public void setFontSize(int fontSize) {
        this.fontSize = Math.max(MIN_FONT_SIZE, Math.min(MAX_FONT_SIZE, fontSize));
    }

    public double getLineSpacing() {
        return lineSpacing;
    }

    public void setLineSpacing(double lineSpacing) {
        this.lineSpacing = Math.max(MIN_LINE_SPACING, Math.min(MAX_LINE_SPACING, lineSpacing));
    }

    public String getCookie() {
        return cookie == null ? "" : cookie;
    }

    public void setCookie(String cookie) {
        this.cookie = cookie == null ? "" : cookie.trim();
    }

    @NotNull
    public Bookmark getBookmark() {
        return bookmark == null ? new Bookmark() : bookmark;
    }

    public void setBookmark(Bookmark bookmark) {
        this.bookmark = bookmark;
    }

    @Nullable
    @Override
    public YuZhSettings getState() {
        return this;
    }

    @Override
    public void loadState(@NotNull YuZhSettings state) {
        XmlSerializerUtil.copyBean(state, this);
        if (bookmark == null) {
            bookmark = new Bookmark();
        }
    }
}
