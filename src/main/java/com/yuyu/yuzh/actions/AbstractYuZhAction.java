package com.yuyu.yuzh.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAware;
import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;

/**
 * 所有 yuZh 快捷键动作的基类。
 *
 * <p>动作是否可用取决于「焦点是否落在 yuZh 面板内」：面板外（例如编辑器里）
 * 动作被置灰，IDEA 就不会吞掉这次按键，字母照常输入。也就是说
 * D / A / S / W 这类单字母快捷键不会干扰写代码。</p>
 *
 * <p>快捷键本身通过 plugin.xml 的 {@code <keyboard-shortcut>} 声明为默认值，
 * 用户可以在 <b>Settings → Keymap</b> 里搜索 "yuZh" 自行改绑或解绑。</p>
 *
 * @author yuyu
 */
public abstract class AbstractYuZhAction extends AnAction implements DumbAware {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.EDT;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        e.getPresentation().setEnabledAndVisible(YuZhPanel.findFocusedPanel() != null);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        YuZhPanel panel = YuZhPanel.findFocusedPanel();
        if (panel != null) {
            perform(panel);
        }
    }

    /**
     * 真正要执行的动作，只有在 yuZh 面板有焦点时才会被调用。
     */
    protected abstract void perform(@NotNull YuZhPanel panel);
}
