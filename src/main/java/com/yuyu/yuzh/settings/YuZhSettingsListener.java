package com.yuyu.yuzh.settings;

import com.intellij.util.messages.Topic;

/**
 * 设置变更通知，用来让已打开的工具窗口立即应用新的字号 / Cookie。
 *
 * @author yuyu
 */
public interface YuZhSettingsListener {

    Topic<YuZhSettingsListener> TOPIC =
            Topic.create("yuZh settings changed", YuZhSettingsListener.class);

    void settingsChanged();
}
