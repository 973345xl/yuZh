package com.yuyu.yuzh.settings;

import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

/**
 * 设置页的界面，纯代码构建，不依赖 GUI Designer 的 .form 文件。
 *
 * @author yuyu
 */
public final class YuZhSettingsComponent {

    private final JPanel panel;
    private final JSpinner fontSizeSpinner;
    private final JSpinner lineSpacingSpinner;
    private final JBTextField cookieField;

    public YuZhSettingsComponent() {
        fontSizeSpinner = new JSpinner(new SpinnerNumberModel(
                YuZhSettings.DEFAULT_FONT_SIZE,
                YuZhSettings.MIN_FONT_SIZE,
                YuZhSettings.MAX_FONT_SIZE,
                1));

        lineSpacingSpinner = new JSpinner(new SpinnerNumberModel(
                YuZhSettings.DEFAULT_LINE_SPACING,
                YuZhSettings.MIN_LINE_SPACING,
                YuZhSettings.MAX_LINE_SPACING,
                0.05d));
        lineSpacingSpinner.setEditor(new JSpinner.NumberEditor(lineSpacingSpinner, "0.00"));

        cookieField = new JBTextField();
        cookieField.getEmptyText().setText("粘贴 zhihu.com 的 Cookie，例如 z_c0=...");

        JBLabel hint = new JBLabel("<html>推荐流需要登录态。<b>浏览器打开 zhihu.com → F12 → Application → Cookies</b>，"
                + "复制 <i>z_c0</i> 等字段，或直接复制整段 Cookie 请求头。留空则只能拿到公开内容。</html>");
        hint.setBorder(JBUI.Borders.emptyTop(6));

        JBLabel shortcutHint = new JBLabel("<html>在项目窗口中按 <b>Alt+W</b> 打开或收起 yuZh。"
                + "阅读时用 <b>A</b> / <b>D</b> 切换内容，按 <b>S</b> 切换评论。"
                + "可在 <b>Settings → Keymap</b> 中搜索 <i>yuZh</i> 修改键位。</html>");

        panel = FormBuilder.createFormBuilder()
                .addLabeledComponent(new JBLabel("正文字号："), fontSizeSpinner)
                .addLabeledComponent(new JBLabel("行距倍数："), lineSpacingSpinner)
                .addLabeledComponent(new JBLabel("知乎 Cookie："), cookieField)
                .addComponent(hint)
                .addComponent(shortcutHint)
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();
        panel.setBorder(JBUI.Borders.empty(8));
    }

    public JPanel getPanel() {
        return panel;
    }

    public JComponent getPreferredFocusedComponent() {
        return fontSizeSpinner;
    }

    public int getFontSize() {
        Object value = fontSizeSpinner.getValue();
        return value instanceof Number ? ((Number) value).intValue() : YuZhSettings.DEFAULT_FONT_SIZE;
    }

    public void setFontSize(int fontSize) {
        fontSizeSpinner.setValue(fontSize);
    }

    public double getLineSpacing() {
        Object value = lineSpacingSpinner.getValue();
        return value instanceof Number ? ((Number) value).doubleValue() : YuZhSettings.DEFAULT_LINE_SPACING;
    }

    public void setLineSpacing(double lineSpacing) {
        lineSpacingSpinner.setValue(lineSpacing);
    }

    @NotNull
    public String getCookie() {
        return cookieField.getText().trim();
    }

    public void setCookie(String cookie) {
        cookieField.setText(cookie == null ? "" : cookie);
    }
}
