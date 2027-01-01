package org.koishi.launcher.h2co3.control;

import android.annotation.SuppressLint;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.koishi.launcher.h2co3.BuildConfig;
import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.activity.JVMCrashActivity;
import org.koishi.launcher.h2co3.control.keyboard.AwtCharSender;
import org.koishi.launcher.h2co3.control.keyboard.TouchCharInput;
import org.koishi.launcher.h2co3.control.view.LogWindow;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridgeCallback;
import org.koishi.launcher.h2co3launcher.keycodes.AWTInputEvent;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherButton;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherImageView;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public class JarExecutorMenu implements MenuCallback, View.OnTouchListener {

    private BaseActivity activity;
    private H2CO3LauncherBridge h2co3LauncherBridge;
    private AWTInput awtInput;

    private View layout;
    private View touchPad;
    private LogWindow logWindow;
    private H2CO3LauncherImageView cursorView;
    private TouchCharInput touchCharInput;
    private boolean clickMode = true;
    private int downX;
    private int downY;
    private long downTime;
    private int initialX;
    private int initialY;
    private boolean firstLog = true;

    @Override
    public void setup(BaseActivity activity, H2CO3LauncherBridge h2co3LauncherBridge) {
        this.activity = activity;
        this.h2co3LauncherBridge = h2co3LauncherBridge;

        this.awtInput = new AWTInput(this);

        touchPad = findViewById(R.id.touch_pad);
        logWindow = findViewById(R.id.log_window);
        cursorView = findViewById(R.id.cursor);
        touchCharInput = findViewById(R.id.input_scanner);
        touchPad.setOnTouchListener(this);
        logWindow.setVisibilityValue(true);
        touchCharInput.setCharacterSender(null, new AwtCharSender(awtInput));
    }

    @Override
    public View getLayout() {
        if (layout == null) {
            layout = org.koishi.launcher.h2co3.control.compose.JarExecutorLayoutFactory.create(this, activity);
        }
        return layout;
    }

    @Override
    @Nullable
    public H2CO3LauncherBridge getBridge() {
        return h2co3LauncherBridge;
    }

    @Override
    public H2CO3LauncherBridgeCallback getCallbackBridge() {
        return new JarExecutorProcessListener(this);
    }

    @Override
    public H2CO3LauncherInput getInput() {
        // Ignore
        return null;
    }

    @Override
    public H2CO3LauncherImageView getCursor() {
        return cursorView;
    }

    @Override
    public int getCursorMode() {
        // Ignore
        return 0;
    }

    @Override
    public void onPause() {
        // Ignore
    }

    @Override
    public void onResume() {
        // Ignore
    }

    @Override
    public void onGraphicOutput() {
        // Ignore
    }

    @Override
    public void onCursorModeChange(int mode) {
        // Ignore
    }

    @Override
    public void onLog(String log) {
        if (log.contains("OR:") || log.contains("ERROR:") || log.contains("INTERNAL ERROR:")) {
            return;
        }
        logWindow.appendLog(log + "\n");
        if (BuildConfig.DEBUG) {
            Log.d("H2CO3Launcher Debug", log);
        }
        try {
            if (firstLog) {
                FileUtils.writeText(new File(h2co3LauncherBridge.getLogPath()), log + "\n");
                firstLog = false;
            } else {
                FileUtils.writeTextWithAppendMode(new File(h2co3LauncherBridge.getLogPath()), log + "\n");
            }
        } catch (IOException e) {
            Logging.LOG.log(Level.WARNING, "Can't log jar executor log to target file", e.getMessage());
        }
    }

    @Override
    public void onExit(int exitCode) {
        if (exitCode != 0) {
            JVMCrashActivity.startCrashActivity(false, activity, exitCode, h2co3LauncherBridge.getLogPath(), h2co3LauncherBridge.getRenderer(), h2co3LauncherBridge.getJava());
            Logging.LOG.log(Level.INFO, "JVM crashed, start jvm crash activity to show errors now!");
        }
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    public void onMenuAction(String action) {
        switch (action) {
            case "force_exit": {
                H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                builder.setMessage(activity.getString(R.string.menu_settings_force_exit_msg));
                builder.setPositiveButton(() -> android.os.Process.killProcess(android.os.Process.myPid()));
                builder.setNegativeButton(null);
                builder.setCancelable(false);
                builder.create().show();
                break;
            }
            case "show_log":
                logWindow.setVisibilityValue(!logWindow.getVisibilityValue());
                break;
            case "mouse_mode":
                clickMode = !clickMode;
                Toast.makeText(activity, clickMode ? activity.getString(R.string.menu_settings_mouse_mode_click) : activity.getString(R.string.menu_settings_mouse_mode_slide), Toast.LENGTH_SHORT).show();
                break;
            case "input":
                touchCharInput.switchKeyboardState();
                break;
            case "copy":
                awtInput.sendKey(' ', AWTInputEvent.VK_CONTROL, 1);
                awtInput.sendKey(' ', AWTInputEvent.VK_C);
                awtInput.sendKey(' ', AWTInputEvent.VK_CONTROL, 0);
                break;
            case "paste":
                awtInput.sendKey(' ', AWTInputEvent.VK_CONTROL, 1);
                awtInput.sendKey(' ', AWTInputEvent.VK_V);
                awtInput.sendKey(' ', AWTInputEvent.VK_CONTROL, 0);
                break;
            case "mouse_left":
                awtInput.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK);
                break;
            case "mouse_right":
                awtInput.sendMousePress(AWTInputEvent.BUTTON3_DOWN_MASK);
                break;
            case "move_up":
                h2co3LauncherBridge.nativeMoveWindow(0, -10);
                break;
            case "move_down":
                h2co3LauncherBridge.nativeMoveWindow(0, 10);
                break;
            case "move_left":
                h2co3LauncherBridge.nativeMoveWindow(-10, 0);
                break;
            case "move_right":
                h2co3LauncherBridge.nativeMoveWindow(10, 0);
                break;
            default:
                break;
        }
    }
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent motionEvent) {
        if (view == touchPad) {
            if (clickMode) {
                awtInput.sendMousePos((int) motionEvent.getX(), (int) motionEvent.getY());
                switch (motionEvent.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        awtInput.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK, true);
                        break;
                    case MotionEvent.ACTION_CANCEL:
                    case MotionEvent.ACTION_UP:
                        awtInput.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK, false);
                        break;
                    default:
                        break;
                }
            } else {
                switch (motionEvent.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = (int) motionEvent.getX();
                        downY = (int) motionEvent.getY();
                        downTime = System.currentTimeMillis();
                        initialX = awtInput.getCursorX();
                        initialY = awtInput.getCursorY();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        int deltaX = (int) (motionEvent.getX() - downX);
                        int deltaY = (int) (motionEvent.getY() - downY);
                        int targetX = Math.max(0, Math.min(touchPad.getMeasuredWidth(), initialX + deltaX));
                        int targetY = Math.max(0, Math.min(touchPad.getMeasuredHeight(), initialY + deltaY));
                        awtInput.sendMousePos(targetX, targetY);
                        break;
                    case MotionEvent.ACTION_CANCEL:
                    case MotionEvent.ACTION_UP:
                        if (System.currentTimeMillis() - downTime <= 100
                                && Math.abs(motionEvent.getX() - downX) <= 10
                                && Math.abs(motionEvent.getY() - downY) <= 10) {
                            awtInput.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK);
                        }
                        break;
                    default:
                        break;
                }
            }
        }
        return true;
    }

    @NonNull
    public final <T extends View> T findViewById(int id) {
        return getLayout().findViewById(id);
    }

    static class JarExecutorProcessListener implements H2CO3LauncherBridgeCallback {

        private final JarExecutorMenu menu;

        public JarExecutorProcessListener(JarExecutorMenu menu) {
            this.menu = menu;
        }

        @Override
        public void onCursorModeChange(int mode) {
            menu.onCursorModeChange(mode);
        }

        @Override
        public void onHitResultTypeChange(int type) {
            // Ignore
        }

        @Override
        public void onLog(String log) {
            menu.onLog(log);
        }

        @Override
        public void onExit(int code) {
            menu.onExit(code);
        }
    }
}
