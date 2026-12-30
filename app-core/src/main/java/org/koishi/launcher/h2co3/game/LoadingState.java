package org.koishi.launcher.h2co3.game;

import android.content.Context;

import org.koishi.launcher.h2co3.util.AppEnv;

public enum LoadingState {
    DEPENDENCIES("launch_state_dependencies"),
    MODS("launch_state_modpack"),
    LOGGING_IN("launch_state_logging_in"),
    LAUNCHING("launch_state_waiting_launching"),
    DONE("launch_state_done");

    private final String messageKey;

    LoadingState(String messageKey) {
        this.messageKey = messageKey;
    }

    public String getLocalizedMessage(Context context) {
        return AppEnv.getString(messageKey);
    }
}