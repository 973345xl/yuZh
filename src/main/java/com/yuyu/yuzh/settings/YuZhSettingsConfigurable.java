package com.yuyu.yuzh.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.options.Configurable;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import java.util.Objects;

/**
 * 「设置 → 工具 → yuZh」页面。
 *
 * @author yuyu
 */
public final class YuZhSettingsConfigurable implements Configurable {

    private YuZhSettingsComponent component;

    @Override
    @Nls(capitalization = Nls.Capitalization.Title)
    public String getDisplayName() {
        return "yuZh";
    }

    @Nullable
    @Override
    public JComponent createComponent() {
        component = new YuZhSettingsComponent();
        return component.getPanel();
    }

    @Nullable
    @Override
    public JComponent getPreferredFocusedComponent() {
        return component == null ? null : component.getPreferredFocusedComponent();
    }

    @Override
    public boolean isModified() {
        YuZhSettings settings = YuZhSettings.getInstance();
        if (component == null) {
            return false;
        }
        return component.getFontSize() != settings.getFontSize()
                || Math.abs(component.getLineSpacing() - settings.getLineSpacing()) > 0.001d
                || !Objects.equals(component.getCookie(), settings.getCookie());
    }

    @Override
    public void apply() {
        if (component == null) {
            return;
        }
        YuZhSettings settings = YuZhSettings.getInstance();
        settings.setFontSize(component.getFontSize());
        settings.setLineSpacing(component.getLineSpacing());
        settings.setCookie(component.getCookie());
        // 通知已打开的工具窗口立即刷新排版
        ApplicationManager.getApplication().getMessageBus()
                .syncPublisher(YuZhSettingsListener.TOPIC)
                .settingsChanged();
    }

    @Override
    public void reset() {
        if (component == null) {
            return;
        }
        YuZhSettings settings = YuZhSettings.getInstance();
        component.setFontSize(settings.getFontSize());
        component.setLineSpacing(settings.getLineSpacing());
        component.setCookie(settings.getCookie());
    }

    @Override
    public void disposeUIResources() {
        component = null;
    }

}
