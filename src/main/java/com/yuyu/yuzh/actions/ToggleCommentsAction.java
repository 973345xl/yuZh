package com.yuyu.yuzh.actions;

import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;

/**
 * 打开 / 关闭评论区。默认键位 S（C 作为别名）。
 *
 * @author yuyu
 */
public final class ToggleCommentsAction extends AbstractYuZhAction {

    @Override
    protected void perform(@NotNull YuZhPanel panel) {
        panel.toggleComments();
    }
}
