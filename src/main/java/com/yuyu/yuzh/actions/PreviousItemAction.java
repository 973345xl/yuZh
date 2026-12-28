package com.yuyu.yuzh.actions;

import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;

/**
 * 上一条内容。默认键位 A（↑ 作为别名）。
 *
 * @author yuyu
 */
public final class PreviousItemAction extends AbstractYuZhAction {

    @Override
    protected void perform(@NotNull YuZhPanel panel) {
        panel.previous();
    }
}
