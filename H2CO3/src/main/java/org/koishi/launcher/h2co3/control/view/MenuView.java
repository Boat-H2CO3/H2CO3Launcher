package org.koishi.launcher.h2co3.control.view;

import java.io.File;

import org.koishi.launcher.h2co3.control.GameMenu;
import org.koishi.launcher.h2co3.H2CO3LauncherApplication;
import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.ConvertUtils;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.gif.GifDrawable;
import com.bumptech.glide.request.target.CustomViewTarget;
import com.bumptech.glide.request.transition.Transition;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

public class MenuView extends View {

    private final int screenWidth;
    private final int screenHeight;

    private final int DEFAULT_WIDTH = ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 40);
    private final int DEFAULT_HEIGHT = ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 40);

    private GameMenu gameMenu;

    private boolean isGif = false;
    private boolean pressed = false;
    private Bitmap icon;
    private Paint strokePaint;
    private Paint areaPaint;
    private Paint iconPaint;
    private Rect srcRect;
    private Rect destRect;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float downRawX;
    private float downRawY;
    private float initialX;
    private float initialY;
    private boolean dragging = false;
    private long downTime;
    public MenuView(Context context) {
        super(context);
        this.screenWidth = AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity());
        this.screenHeight = AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity());
    }

    public MenuView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        this.screenWidth = AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity());
        this.screenHeight = AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity());
    }
    public MenuView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        this.screenWidth = AndroidUtils.getScreenWidth(H2CO3LauncherApplication.getCurrentActivity());
        this.screenHeight = AndroidUtils.getScreenHeight(H2CO3LauncherApplication.getCurrentActivity());
    }

    public void setup(GameMenu gameMenu) {
        this.gameMenu = gameMenu;

        strokePaint = new Paint();
        strokePaint.setAntiAlias(true);
        strokePaint.setColor(Color.DKGRAY);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 2));

        areaPaint = new Paint();
        areaPaint.setAntiAlias(true);

        iconPaint = new Paint();
        iconPaint.setAntiAlias(true);

        initIcon();
        if (!isGif) {
            srcRect = new Rect(0, 0, icon.getWidth(), icon.getHeight());
            destRect = new Rect(ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 6),
                    ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 6),
                    ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 34),
                    ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 34));
        }
    }

    public void initPosition() {
        post(() -> {
            ViewGroup.LayoutParams layoutParams = getLayoutParams();
            layoutParams.width = DEFAULT_WIDTH;
            layoutParams.height = DEFAULT_HEIGHT;
            setLayoutParams(layoutParams);
            setX((float) (screenWidth * gameMenu.getMenuSetting().getMenuPositionX()));
            setY((float) (screenHeight * gameMenu.getMenuSetting().getMenuPositionY()));
        });
    }

    private void initIcon() {
        if (new File(H2CO3LauncherTools.FILES_DIR, "menu_icon.png").exists()) {
            icon = BitmapFactory.decodeFile(new File(H2CO3LauncherTools.FILES_DIR, "menu_icon.png").getAbsolutePath());
        } else if (new File(H2CO3LauncherTools.FILES_DIR, "menu_icon.gif").exists()) {
            isGif = true;
            Glide.with(this).asGif().skipMemoryCache(true).load(new File(H2CO3LauncherTools.FILES_DIR, "menu_icon.gif")).into(new CustomViewTarget<MenuView, GifDrawable>(this) {
                @Override
                public void onLoadFailed(@Nullable Drawable errorDrawable) {
                }

                @Override
                public void onResourceReady(@NonNull GifDrawable resource, @Nullable Transition<? super GifDrawable> transition) {
                    setBackground(resource);
                    resource.start();
                }

                @Override
                protected void onResourceCleared(@Nullable Drawable placeholder) {
                }
            });
        } else {
            icon = BitmapFactory.decodeResource(H2CO3LauncherApplication.getCurrentActivity().getResources(), R.drawable.img_command);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (isGif) {
            return;
        }
        if (pressed) {
            areaPaint.setColor(H2CO3LauncherApplication.getCurrentActivity().getColor(org.koishi.launcher.h2co3.R.color.ui_bg_color));
        } else {
            areaPaint.setColor(Color.TRANSPARENT);
        }
        canvas.drawCircle(getMeasuredWidth() >> 1, getMeasuredHeight() >> 1, (getMeasuredWidth() >> 1) - ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 1), strokePaint);
        canvas.drawCircle(getMeasuredWidth() >> 1, getMeasuredHeight() >> 1, (getMeasuredWidth() >> 1) - ConvertUtils.dip2px(H2CO3LauncherApplication.getCurrentActivity(), 2), areaPaint);
        canvas.drawBitmap(icon, srcRect, destRect, iconPaint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = event.getPointerId(0);
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                initialX = getX();
                initialY = getY();
                downTime = System.currentTimeMillis();
                dragging = false;
                pressed = true;
                invalidate();
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                if (activePointerId == MotionEvent.INVALID_POINTER_ID
                        || event.findPointerIndex(activePointerId) < 0) {
                    break;
                }
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && (Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                        || Math.abs(dy) > ViewConfiguration.get(getContext()).getScaledTouchSlop())) {
                    dragging = true;
                }
                if (dragging && !gameMenu.getMenuSetting().isLockMenuView()) {
                    float targetX = Math.max(0, Math.min(screenWidth - getMeasuredWidth(), initialX + dx));
                    float targetY = Math.max(0, Math.min(screenHeight - getMeasuredHeight(), initialY + dy));
                    setX(targetX);
                    setY(targetY);
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == activePointerId) {
                    if (dragging) {
                        commitPosition();
                    }
                    finishGesture();
                }
                break;
            case MotionEvent.ACTION_UP:
                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    break;
                }
                if (!dragging && System.currentTimeMillis() - downTime <= ViewConfiguration.getLongPressTimeout()) {
                    ((DrawerLayout) gameMenu.getLayout()).openDrawer(GravityCompat.START, true);
                    ((DrawerLayout) gameMenu.getLayout()).openDrawer(GravityCompat.END, true);
                }
                if (dragging) {
                    commitPosition();
                }
                finishGesture();
                break;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    commitPosition();
                }
                finishGesture();
                break;
        }
        return true;
    }

    private void commitPosition() {
        if (gameMenu == null) {
            return;
        }
        gameMenu.getMenuSetting().setMenuPositionX(getX() / screenWidth);
        gameMenu.getMenuSetting().setMenuPositionY(getY() / screenHeight);
    }

    private void finishGesture() {
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        dragging = false;
        pressed = false;
        invalidate();
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }
}
