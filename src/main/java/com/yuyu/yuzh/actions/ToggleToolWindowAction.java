package com.yuyu.yuzh.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;
import com.yuyu.yuzh.ui.YuZhPanel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 在当前项目中打开或收起 yuZh 工具窗口。
 */
public final class ToggleToolWindowAction extends DumbAwareAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.EDT;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        e.getPresentation().setEnabled(findAvailableWindow(e) != null);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        ToolWindow window = findAvailableWindow(e);
        if (window == null) {
            return;
        }
        if (!window.isVisible()) {
            window.activate(null);
            return;
        }

        Content content = window.getContentManager().getSelectedContent();
        YuZhPanel panel = content == null ? null : YuZhPanel.findPanel(content.getComponent());
        if (panel != null) {
            panel.hideWindow();
        } else {
            window.hide();
        }
    }

    private static @Nullable ToolWindow findAvailableWindow(AnActionEvent event) {
        Project project = event.getProject();
        if (project == null || project.isDisposed()) {
            return null;
        }
        ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("yuZh");
        return window != null && window.isAvailable() ? window : null;
    }
}
