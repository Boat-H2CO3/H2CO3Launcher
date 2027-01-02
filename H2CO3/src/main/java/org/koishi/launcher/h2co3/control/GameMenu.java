package org.koishi.launcher.h2co3.control;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.logging.Level;
import java.util.UUID;

import org.koishi.launcher.h2co3.activity.JVMActivity;
import org.koishi.launcher.h2co3.activity.JVMCrashActivity;
import org.koishi.launcher.h2co3.BuildConfig;
import org.koishi.launcher.h2co3.component.BaseActivity;
import org.koishi.launcher.h2co3.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherImageView;
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherProgressBar;
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherTextView;
import org.koishi.launcher.h2co3.control.data.ButtonStyles;
import org.koishi.launcher.h2co3.control.data.ControlButtonData;
import org.koishi.launcher.h2co3.control.data.ControlDirectionData;
import org.koishi.launcher.h2co3.control.data.ControlViewGroup;
import org.koishi.launcher.h2co3.control.data.CustomControl;
import org.koishi.launcher.h2co3.control.data.DirectionStyles;
import org.koishi.launcher.h2co3.control.data.QuickInputTexts;
import org.koishi.launcher.h2co3.control.keyboard.LwjglCharSender;
import org.koishi.launcher.h2co3.control.keyboard.TouchCharInput;
import org.koishi.launcher.h2co3.control.view.GameItemBar;
import org.koishi.launcher.h2co3.control.view.LogWindow;
import org.koishi.launcher.h2co3.control.view.MenuView;
import org.koishi.launcher.h2co3.control.view.TouchPad;
import org.koishi.launcher.h2co3.control.view.ViewManager;
import org.koishi.launcher.h2co3.H2CO3LauncherApplication;
import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.setting.Controller;
import org.koishi.launcher.h2co3.setting.Controllers;
import org.koishi.launcher.h2co3.setting.GameOption;
import org.koishi.launcher.h2co3.setting.MenuSetting;
import org.koishi.launcher.h2co3.touch.TouchController;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.ConvertUtils;
import org.koishi.launcher.h2co3core.fakefx.beans.property.BooleanProperty;
import org.koishi.launcher.h2co3core.fakefx.beans.property.IntegerProperty;
import org.koishi.launcher.h2co3core.fakefx.beans.property.ObjectProperty;
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleBooleanProperty;
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleIntegerProperty;
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleObjectProperty;
import org.koishi.launcher.h2co3core.fakefx.collections.FXCollections;
import org.koishi.launcher.h2co3core.fakefx.collections.ObservableList;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridgeCallback;
import org.koishi.launcher.h2co3launcher.keycodes.H2CO3LauncherKeycodes;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;

import com.google.gson.GsonBuilder;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.drawerlayout.widget.DrawerLayout;
import fr.spse.gamepad_remapper.Remapper;
import kotlin.Unit;

public class GameMenu implements MenuCallback {

    private final BooleanProperty editModeProperty = new SimpleBooleanProperty(this, "editMode", false);
    private final IntegerProperty cursorModeProperty = new SimpleIntegerProperty(this, "cursorMode", H2CO3LauncherBridge.CursorEnabled);
    private final BooleanProperty showViewBoundariesProperty = new SimpleBooleanProperty(this, "showViewBoundaries", false);
    private final BooleanProperty hideAllViewsProperty = new SimpleBooleanProperty(this, "hideAllViews", false);
    private final ObjectProperty<Controller> controllerProperty = new SimpleObjectProperty<>(this, "controller", null);
    private final ObjectProperty<ControlViewGroup> viewGroupProperty = new SimpleObjectProperty<>(this, "viewGroup", null);
    private boolean simulated;
    private BaseActivity activity;
    @Nullable
    private H2CO3LauncherBridge h2co3LauncherBridge;
    private H2CO3LauncherInput h2co3LauncherInput;
    private MenuSetting menuSetting;
    private int hitResultType = H2CO3LauncherBridge.HIT_RESULT_TYPE_UNKNOWN;
    private int cursorX;
    private int cursorY;
    private int pointerX;
    private int pointerY;
    private View layout;
    private RelativeLayout baseLayout;
    private TouchPad touchPad;
    private GameItemBar gameItemBar;
    private LogWindow logWindow;
    private H2CO3LauncherTextView fpsText;
    private TouchCharInput touchCharInput;
    private H2CO3LauncherProgressBar launchProgress;
    private H2CO3LauncherImageView cursorView;
    private ViewManager viewManager;
    private Gyroscope gyroscope;
    private long time = 0;
    private volatile boolean fpsOverlayActive = false;
    private MenuView menuView;
    private TouchController touchController;
    private boolean firstLog = true;

    public void setMenuView(MenuView menuView) {
        this.menuView = menuView;
    }

    public BaseActivity getActivity() {
        return activity;
    }

    public boolean isSimulated() {
        return simulated;
    }

    public MenuSetting getMenuSetting() {
        return menuSetting;
    }

    @Override
    public int getCursorMode() {
        return cursorModeProperty.get();
    }

    public int getHitResultType() {
        return hitResultType;
    }

    public int getCursorX() {
        return cursorX;
    }

    public void setCursorX(int cursorX) {
        this.cursorX = cursorX;
    }

    public int getCursorY() {
        return cursorY;
    }

    public void setCursorY(int cursorY) {
        this.cursorY = cursorY;
    }

    public int getPointerX() {
        return pointerX;
    }

    public void setPointerX(int pointerX) {
        this.pointerX = pointerX;
    }

    public int getPointerY() {
        return pointerY;
    }

    public void setPointerY(int pointerY) {
        this.pointerY = pointerY;
    }

    public ViewManager getViewManager() {
        return viewManager;
    }

    public RelativeLayout getBaseLayout() {
        return baseLayout;
    }

    public TouchPad getTouchPad() {
        return touchPad;
    }

    public TouchCharInput getTouchCharInput() {
        return touchCharInput;
    }

    public BooleanProperty editModeProperty() {
        return editModeProperty;
    }

    public boolean isEditMode() {
        return editModeProperty.get();
    }

    public void setEditMode(boolean editMode) {
        editModeProperty.set(editMode);
    }

    public IntegerProperty cursorModeProperty() {
        return cursorModeProperty;
    }

    public BooleanProperty showViewBoundariesProperty() {
        return showViewBoundariesProperty;
    }

    public boolean isShowViewBoundaries() {
        return showViewBoundariesProperty.get();
    }

    public void setShowViewBoundaries(boolean showViewBoundaries) {
        showViewBoundariesProperty.set(showViewBoundaries);
    }

    public BooleanProperty hideAllViewsProperty() {
        return hideAllViewsProperty;
    }

    public boolean isHideAllViews() {
        return hideAllViewsProperty.get();
    }

    public void setHideAllViews(boolean viewVisible) {
        hideAllViewsProperty.set(viewVisible);
    }

    public ObjectProperty<Controller> controllerProperty() {
        return controllerProperty;
    }

    public Controller getController() {
        return controllerProperty.get();
    }

    public void setController(Controller controller) {
        controllerProperty.set(controller);
    }

    public ObjectProperty<ControlViewGroup> viewGroupProperty() {
        return viewGroupProperty;
    }

    @Nullable
    public ControlViewGroup getViewGroup() {
        return viewGroupProperty.get();
    }

    public void setViewGroup(ControlViewGroup viewGroup) {
        viewGroupProperty.set(viewGroup);
    }

    public void refreshViewGroupSelection() {
        Controller controller = controllerProperty.get();
        if (controller != null && controller.viewGroups() != null && !controller.viewGroups().isEmpty()) {
            ControlViewGroup current = getViewGroup();
            if (current == null || !controller.viewGroups().contains(current)) {
                viewGroupProperty.set(controller.viewGroups().get(0));
            }
        } else {
            viewGroupProperty.set(null);
        }
    }

    private void initLeftMenu() {
        controllerProperty.addListener(invalidate -> refreshViewGroupSelection());
        refreshViewGroupSelection();
    }

    private void initRightMenu() {
        menuSetting.getHideMenuViewViewProperty().addListener(observable -> {
            if (menuView != null) {
                menuView.setVisibility(menuSetting.isHideMenuView() ? View.INVISIBLE : View.VISIBLE);
            }
            if (!isHideAllViews() && getLayout() instanceof DrawerLayout) {
                ((DrawerLayout) getLayout()).setDrawerLockMode(menuSetting.isHideMenuView() ? DrawerLayout.LOCK_MODE_UNLOCKED : DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            }
        });

        logWindow.visibilityProperty().setValue(menuSetting.isShowLog());
        menuSetting.getShowLogProperty().addListener(observable -> {
            logWindow.visibilityProperty().setValue(menuSetting.isShowLog());
        });
    }

    @Override
    public void setup(BaseActivity activity, H2CO3LauncherBridge h2co3LauncherBridge) {
        this.activity = activity;
        this.h2co3LauncherBridge = h2co3LauncherBridge;
        this.simulated = h2co3LauncherBridge == null;
        this.h2co3LauncherInput = new H2CO3LauncherInput(this);
        if (!Controllers.isInitialized()) {
            Controllers.init();
        }
        if (!ButtonStyles.isInitialized()) {
            ButtonStyles.init();
        }
        if (!DirectionStyles.isInitialized()) {
            DirectionStyles.init();
        }
        if (!QuickInputTexts.isInitialized()) {
            QuickInputTexts.init();
        }

        if (Files.exists(new File(H2CO3LauncherTools.FILES_DIR + "/menu_setting.json").toPath())) {
            try {
                this.menuSetting = new GsonBuilder()
                        .setPrettyPrinting()
                        .create()
                        .fromJson(FileUtils.readText(new File(H2CO3LauncherTools.FILES_DIR + "/menu_setting.json")), MenuSetting.class);
                //如果文件损坏，menuSetting可能为空
                if (this.menuSetting == null) {
                    this.menuSetting = new MenuSetting();
                    new File(H2CO3LauncherTools.FILES_DIR + "/menu_setting.json").delete();
                }
            } catch (IOException e) {
                Logging.LOG.log(Level.WARNING, "Failed to load menu setting, use default", e);
                this.menuSetting = new MenuSetting();
            }
        } else {
            this.menuSetting = new MenuSetting();
        }

        this.menuSetting.addPropertyChangedListener(observable -> {
            try {
                String content = new GsonBuilder().setPrettyPrinting().create().toJson(menuSetting);
                FileUtils.writeText(new File(H2CO3LauncherTools.FILES_DIR + "/menu_setting.json"), content);
            } catch (Exception e) {
                Logging.LOG.log(Level.SEVERE, "Failed to save menu setting", e);
            }
        });

        editModeProperty.set(isSimulated());
        android.os.Bundle controllerExtras = activity.getIntent() != null ? activity.getIntent().getExtras() : null;
        String initialControllerId = controllerExtras != null ? controllerExtras.getString("controller") : null;
        Controller initialController = Controllers.findControllerById(initialControllerId);
        if (initialController == null && !Controllers.getControllers().isEmpty()) {
            initialController = Controllers.getControllers().get(0);
        }
        controllerProperty.set(initialController);

        baseLayout = findViewById(R.id.base_layout);
        touchPad = findViewById(R.id.touch_pad);
        gameItemBar = findViewById(R.id.game_item_bar);
        logWindow = findViewById(R.id.log_window);
        fpsText = findViewById(R.id.fps);
        touchCharInput = findViewById(R.id.input_scanner);
        launchProgress = findViewById(R.id.launch_progress);
        cursorView = findViewById(R.id.cursor);

        if (!isSimulated()) {
            launchProgress.setVisibility(View.VISIBLE);
            touchPad.post(() -> gameItemBar.setup(this));
        }
        touchPad.init(this);
        touchCharInput.setCharacterSender(this, new LwjglCharSender(this));
        ViewGroup.LayoutParams layoutParams = cursorView.getLayoutParams();
        layoutParams.width = ConvertUtils.dip2px(activity, menuSetting.getMouseSizeProperty().get());
        layoutParams.height = ConvertUtils.dip2px(activity, menuSetting.getMouseSizeProperty().get());
        cursorView.setLayoutParams(layoutParams);
        menuSetting.getMouseSizeProperty().addListener(observable -> {
            ViewGroup.LayoutParams params = cursorView.getLayoutParams();
            params.width = ConvertUtils.dip2px(activity, menuSetting.getMouseSizeProperty().get());
            params.height = ConvertUtils.dip2px(activity, menuSetting.getMouseSizeProperty().get());
            cursorView.setLayoutParams(params);
        });

        gyroscope = new Gyroscope(this);
        gyroscope.enableProperty().bind(menuSetting.getEnableGyroscopeProperty());

        viewManager = new ViewManager(this);

        initLeftMenu();
        initRightMenu();

        viewManager.setup();

        if (new File(H2CO3LauncherTools.FILES_DIR, "cursor.png").exists()) {
            Bitmap bitmap = BitmapFactory.decodeFile(new File(H2CO3LauncherTools.FILES_DIR, "cursor.png").getAbsolutePath());
            BitmapDrawable drawable = new BitmapDrawable(getActivity().getResources(), bitmap);
            getCursor().setImageDrawable(drawable);
        }

        if (getBridge() != null && getBridge().hasTouchController()) {
            touchController = new TouchController(getActivity(), AndroidUtils.getScreenWidth(getActivity()), AndroidUtils.getScreenHeight(getActivity()));
        }
    }

    @Override
    public View getLayout() {
        if (layout == null) {
            layout = org.koishi.launcher.h2co3.control.compose.GameMenuRootFactory.create(this);
        }
        return layout;
    }

    @Override    @Nullable
    public H2CO3LauncherBridge getBridge() {
        return h2co3LauncherBridge;
    }

    @Override
    public H2CO3LauncherBridgeCallback getCallbackBridge() {
        return new H2CO3LauncherProcessListener(this);
    }

    @Override
    public H2CO3LauncherInput getInput() {
        return h2co3LauncherInput;
    }

    @Override
    public H2CO3LauncherImageView getCursor() {
        return cursorView;
    }

    @Override
    public void onPause() {
        if (cursorModeProperty.get() == H2CO3LauncherBridge.CursorDisabled) {
            h2co3LauncherInput.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ESC, true);
            h2co3LauncherInput.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ESC, false);
        }
        gyroscope.disableSensor();
    }

    @Override
    public void onResume() {
        if (menuSetting != null && menuSetting.isEnableGyroscope() && gyroscope != null) {
            gyroscope.enableSensor();
        }
    }

    @Override
    public void onGraphicOutput() {
        baseLayout.setBackground(null);
        baseLayout.removeView(launchProgress);
    }

    @Override
    public void onCursorModeChange(int mode) {
        this.cursorModeProperty.set(mode);
        activity.runOnUiThread(() -> {
            if (mode == H2CO3LauncherBridge.CursorEnabled) {
                getCursor().setVisibility(View.VISIBLE);
                gameItemBar.setVisibility(View.GONE);
                getInput().setPointer(AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity()) / 2, AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity()) / 2, "Gyro");
            } else {
                getCursor().setVisibility(View.GONE);
                if (getBridge() != null && !getBridge().hasTouchController()) {
                    gameItemBar.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    @Override
    public void onLog(String log) {
        if (h2co3LauncherBridge != null) {
            if (log.contains("version string:") || log.contains("OR:") || log.contains("ERROR:") || log.contains("INTERNAL ERROR:")) {
                return;
            }
            logWindow.appendLog(log);
            if (BuildConfig.DEBUG) {
                Log.d("H2CO3Launcher Debug", log);
            }
            try {
                if (firstLog) {
                    FileUtils.writeText(new File(h2co3LauncherBridge.getLogPath()), log);
                    firstLog = false;
                } else {
                    FileUtils.writeTextWithAppendMode(new File(h2co3LauncherBridge.getLogPath()), log);
                }
            } catch (IOException e) {
                Logging.LOG.log(Level.WARNING, "Can't log game log to target file", e.getMessage());
            }
        }
    }

    @Override
    public void onExit(int exitCode) {
        if (exitCode != 0 && h2co3LauncherBridge != null) {
            JVMCrashActivity.startCrashActivity(true, activity, exitCode, h2co3LauncherBridge.getLogPath(), h2co3LauncherBridge.getRenderer(), h2co3LauncherBridge.getJava());
            Logging.LOG.log(Level.INFO, "JVM crashed, start jvm crash activity to show errors now!");
        }
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    @NonNull
    public final <T extends View> T findViewById(int id) {
        return getLayout().findViewById(id);
    }

    public void openQuickInput() {
        QuickInputDialog dialog = new QuickInputDialog(activity, this);
        dialog.show();
    }

    public void openManageViewGroups() {
        ViewGroupDialog dialog = new ViewGroupDialog(getActivity(), this, false, FXCollections.observableList(new ArrayList<>()), null);
        dialog.show();
    }

    public void addControlButton() {
        if (getViewGroup() == null) {
            Toast.makeText(getActivity(), getActivity().getString(R.string.edit_view_no_group), Toast.LENGTH_SHORT).show();
        } else {
            EditViewDialog dialog = new EditViewDialog(getActivity(), new ControlButtonData(UUID.randomUUID().toString()), this, new EditViewDialog.Callback() {
                @Override
                public void onPositive(CustomControl view) {
                    viewManager.addView(view);
                }

                @Override
                public void onClone(CustomControl view) {
                    // Ignore
                }

                @Override
                public void onDelete() {
                    // Default no-op
                }
            }, false);
            dialog.show();
        }
    }

    public void addControlDirection() {
        if (getViewGroup() == null) {
            Toast.makeText(getActivity(), getActivity().getString(R.string.edit_view_no_group), Toast.LENGTH_SHORT).show();
        } else {
            EditViewDialog dialog = new EditViewDialog(getActivity(), new ControlDirectionData(UUID.randomUUID().toString()), this, new EditViewDialog.Callback() {
                @Override
                public void onPositive(CustomControl view) {
                    viewManager.addView(view);
                }

                @Override
                public void onClone(CustomControl view) {
                    // Ignore
                }

                @Override
                public void onDelete() {
                    // Default no-op
                }
            }, false);
            dialog.show();
        }
    }

    public void openButtonStyleManager() {
        ButtonStyleDialog dialog = new ButtonStyleDialog(getActivity(), false, null, null);
        dialog.show();
    }

    public void openDirectionStyleManager() {
        DirectionStyleDialog dialog = new DirectionStyleDialog(getActivity(), false, null, null);
        dialog.show();
    }

    public void openSendKeycodeDialog() {
        ObservableList<Integer> list = FXCollections.observableList(new ArrayList<>());
        new SelectKeycodeDialog(getActivity(), list, false, true, (dialog) -> {
            Schedulers.io().execute(() -> {
                list.forEach(key -> getInput().sendKeyEvent(key, true));
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ignore) {
                }
                list.forEach(key -> getInput().sendKeyEvent(key, false));
            });
            return Unit.INSTANCE;
        }).show();
    }

    public void resetGamepadMapper() {
        Remapper.wipePreferences(getActivity());
        getInput().resetMapper();
    }

    public void openGamepadButtonBinding() {
        new GamepadButtonBindingDialog(getActivity(), menuSetting.getGamepadButtonBindingProperty()).show();
    }

    public void confirmForceExit() {
        H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
        builder.setMessage(activity.getString(R.string.menu_settings_force_exit_msg));
        builder.setPositiveButton(() -> android.os.Process.killProcess(android.os.Process.myPid()));
        builder.setNegativeButton(null);
        builder.setCancelable(false);
        builder.create().show();
    }

    public void setFpsOverlayVisible(boolean isChecked) {
        fpsOverlayActive = isChecked;
        if (isSimulated()) {
            return;
        }
        if (isChecked) {
            Schedulers.io().execute(() -> {
                H2CO3LauncherBridge.getFps();
                while (fpsOverlayActive) {
                    if (System.currentTimeMillis() - time >= 1000) {
                        Schedulers.androidUIThread().execute(() -> {
                            if (fpsOverlayActive) {
                                fpsText.setText("FPS:" + H2CO3LauncherBridge.getFps());
                            }
                        });
                        time = System.currentTimeMillis();
                    }
                }
            });
        } else {
            fpsText.setText("");
        }
    }

    public void applyItemBarScale(int value) {
        menuSetting.setItemBarScale(value);
        GameOption.GameOptionListener optionListener = gameItemBar.getOptionListener();
        if (optionListener != null) {
            optionListener.onOptionChanged();
        }
    }

    public void applyWindowScale(int percent) {
        double doubleValue = percent / 100d;
        menuSetting.setWindowScale(doubleValue);
        if (H2CO3LauncherBridge.FORCE_RESOLUTION) {
            return;
        }
        int screenWidth = AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity());
        int screenHeight = AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity());
        if (h2co3LauncherBridge != null) {
            h2co3LauncherBridge.setScaleFactor(doubleValue);
            int width = (int) ((screenWidth + menuSetting.getCursorOffset()) * doubleValue);
            int height = (int) (screenHeight * doubleValue);
            h2co3LauncherBridge.getSurfaceTexture().setDefaultBufferSize(width, height);
            h2co3LauncherBridge.pushEventWindow(width, height);
        }
    }

    public void applyCursorOffset(int offset) {
        menuSetting.setCursorOffset(offset);
        if (H2CO3LauncherBridge.FORCE_RESOLUTION) {
            return;
        }
        int screenWidth = AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity());
        int screenHeight = AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity());
        if (h2co3LauncherBridge != null) {
            double scaleFactor = h2co3LauncherBridge.getScaleFactor();
            int width = (int) ((screenWidth + offset) * scaleFactor);
            int height = (int) (screenHeight * scaleFactor);
            h2co3LauncherBridge.getSurfaceTexture().setDefaultBufferSize(width, height);
            h2co3LauncherBridge.pushEventWindow(width, height);
        }
    }
    public void applyForceResolution(boolean enabled, int width, int height) {
        menuSetting.setForceResolution(enabled);
        menuSetting.setForceResolutionWidth(width);
        menuSetting.setForceResolutionHeight(height);
        H2CO3LauncherBridge.setForceResolution(enabled, width, height);
        Activity activity = H2CO3LauncherApplication.getCurrentActivity();
        if (activity instanceof JVMActivity) {
            ((JVMActivity) activity).applyForceResolutionLayout();
        }
        if (h2co3LauncherBridge != null && h2co3LauncherBridge.getSurfaceTexture() != null) {
            int w = enabled ? width : (int) ((AndroidUtils.getScreenWidth(activity) + menuSetting.getCursorOffset()) * h2co3LauncherBridge.getScaleFactor());
            int h = enabled ? height : (int) (AndroidUtils.getScreenHeight(activity) * h2co3LauncherBridge.getScaleFactor());
            h2co3LauncherBridge.getSurfaceTexture().setDefaultBufferSize(w, h);
            h2co3LauncherBridge.pushEventWindow(w, h);
        }
    }

    @Nullable
    public TouchController getTouchController() {
        return touchController;
    }

    static class H2CO3LauncherProcessListener implements H2CO3LauncherBridgeCallback {

        private final GameMenu gameMenu;

        public H2CO3LauncherProcessListener(GameMenu gameMenu) {
            this.gameMenu = gameMenu;
        }

        @Override
        public void onCursorModeChange(int mode) {
            gameMenu.onCursorModeChange(mode);
        }

        @Override
        public void onHitResultTypeChange(int type) {
            gameMenu.hitResultType = type;
        }

        @Override
        public void onLog(String log) {
            gameMenu.onLog(log);
        }

        @Override
        public void onExit(int code) {
            gameMenu.onExit(code);
        }
    }
}
