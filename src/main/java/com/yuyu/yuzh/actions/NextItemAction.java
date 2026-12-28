package com.yuyu.yuzh.actions;

import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;

/**
 * 下一条内容。默认键位 D（↓ 作为别名）。
 *
 * @author yuyu
 */
public final class NextItemAction extends AbstractYuZhAction {

    @Override
    protected void perform(@NotNull YuZhPanel panel) {
        panel.next();
    }
}
