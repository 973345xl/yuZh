package com.yuyu.yuzh.actions;

import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;

/**
 * 老板键：立即隐藏工具窗口。默认键位 W。
 *
 * @author yuyu
 */
public final class HideToolWindowAction extends AbstractYuZhAction {

    @Override
    protected void perform(@NotNull YuZhPanel panel) {
        panel.hideWindow();
    }
}
