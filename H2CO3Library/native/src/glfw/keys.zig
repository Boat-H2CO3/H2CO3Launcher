//! Key/scancode tables, input state transitions and event dispatch.
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const common = st.common;

pub fn translateKey(scancode: c_int) c_int {
    if (scancode < 0 or scancode > 255) return K.GLFW_KEY_UNKNOWN;
    return st.keydata.kc_lut[@intCast(scancode)];
}

pub fn translateMods(state: c_int) c_int {
    var mods: c_int = 0;
    if ((state & common.abi.ShiftMask) != 0) mods |= K.GLFW_MOD_SHIFT;
    if ((state & common.abi.ControlMask) != 0) mods |= K.GLFW_MOD_CONTROL;
    if ((state & common.abi.Mod1Mask) != 0) mods |= K.GLFW_MOD_ALT;
    if ((state & common.abi.Mod4Mask) != 0) mods |= K.GLFW_MOD_SUPER;
    if ((state & common.abi.LockMask) != 0) mods |= K.GLFW_MOD_CAPS_LOCK;
    if ((state & common.abi.Mod2Mask) != 0) mods |= K.GLFW_MOD_NUM_LOCK;
    return mods;
}

pub fn getKeyScancodeImpl(key: c_int) c_int {
    if (key < K.GLFW_KEY_SPACE or key > st.GLFW_KEY_LAST) {
        st.setErrorFmt(K.GLFW_INVALID_ENUM, "Invalid key {d}", .{key});
        return K.GLFW_RELEASE;
    }
    return st.keydata.scancodes[@intCast(key)];
}

pub fn getScancodeNameImpl(scancode: c_int) [*c]const u8 {
    if (scancode < 0 or scancode > 0xff) return null;
    const k = st.keydata.kc_lut[@intCast(scancode)];
    if (k == K.GLFW_KEY_UNKNOWN or k < 0 or k > st.GLFW_KEY_LAST) return null;
    return st.keydata.keynames[@intCast(k)];
}

pub fn getKeyNameImpl(key: c_int, scancode_in: c_int) [*c]const u8 {
    var scancode = scancode_in;
    if (key != K.GLFW_KEY_UNKNOWN) {
        if (key != K.GLFW_KEY_KP_EQUAL and
            (key < K.GLFW_KEY_KP_0 or key > K.GLFW_KEY_KP_ADD) and
            (key < K.GLFW_KEY_APOSTROPHE or key > 162))
        {
            return null;
        }
        scancode = st.keydata.scancodes[@intCast(key)];
    }
    return getScancodeNameImpl(scancode);
}

pub fn inputKey(w: ?*st.Window, key: c_int, scancode: c_int, action_in: c_int, mods_in: c_int) void {
    const win = w orelse return;
    var action = action_in;
    var mods = mods_in;

    if (key >= 0 and key <= st.GLFW_KEY_LAST) {
        const idx: usize = @intCast(key);
        var repeated = false;
        if (action == K.GLFW_RELEASE and win.keys[idx] == @as(u8, @intCast(K.GLFW_RELEASE))) return;
        if (action == K.GLFW_PRESS and win.keys[idx] == @as(u8, @intCast(K.GLFW_PRESS))) repeated = true;

        if (action == K.GLFW_RELEASE and win.stickyKeys != 0) {
            win.keys[idx] = st._GLFW_STICK;
        } else {
            win.keys[idx] = @intCast(action);
        }
        if (repeated) action = K.GLFW_REPEAT;
    }

    if (win.lockKeyMods == 0) mods &= ~(K.GLFW_MOD_CAPS_LOCK | K.GLFW_MOD_NUM_LOCK);
    if (win.callbacks.key) |cb| cb(st.toGlfw(win), key, scancode, action, mods);
}

pub fn inputChar(w: ?*st.Window, codepoint: c_uint, mods_in: c_int, plain: bool) void {
    const win = w orelse return;
    if (codepoint < 32 or (codepoint > 126 and codepoint < 160)) return;
    var mods = mods_in;
    if (win.lockKeyMods == 0) mods &= ~(K.GLFW_MOD_CAPS_LOCK | K.GLFW_MOD_NUM_LOCK);
    if (win.callbacks.charmods) |cb| cb(st.toGlfw(win), codepoint, mods);
    if (plain) {
        if (win.callbacks.character) |cb| cb(st.toGlfw(win), codepoint);
    }
}

pub fn inputScroll(w: ?*st.Window, xoffset: f64, yoffset: f64) void {
    const win = w orelse return;
    if (win.callbacks.scroll) |cb| cb(st.toGlfw(win), xoffset, yoffset);
}

pub fn inputMouseClick(w: ?*st.Window, button: c_int, action: c_int, mods_in: c_int) void {
    const win = w orelse return;
    if (button < 0 or button > st.GLFW_MOUSE_BUTTON_LAST) return;
    var mods = mods_in;
    if (win.lockKeyMods == 0) mods &= ~(K.GLFW_MOD_CAPS_LOCK | K.GLFW_MOD_NUM_LOCK);
    const idx: usize = @intCast(button);
    if (action == K.GLFW_RELEASE and win.stickyMouseButtons != 0) {
        win.mouseButtons[idx] = st._GLFW_STICK;
    } else {
        win.mouseButtons[idx] = @intCast(action);
    }
    if (win.callbacks.mouseButton) |cb| cb(st.toGlfw(win), button, action, mods);
}

pub fn inputCursorPos(w: ?*st.Window, xpos: f64, ypos: f64) void {
    const win = w orelse return;
    if (win.virtualCursorPosX == xpos and win.virtualCursorPosY == ypos) return;
    win.virtualCursorPosX = xpos;
    win.virtualCursorPosY = ypos;
    if (win.cursorMode != K.GLFW_CURSOR_DISABLED) {
        win.cursorPosX = xpos;
        win.cursorPosY = ypos;
    }
    if (win.callbacks.cursorPos) |cb| cb(st.toGlfw(win), xpos, ypos);
}

pub fn releaseWindowInputs(win: *st.Window) void {
    for (0..win.keys.len) |i| {
        if (win.keys[i] == @as(u8, @intCast(K.GLFW_PRESS))) {
            win.keys[i] = @intCast(K.GLFW_RELEASE);
            if (win.callbacks.key) |cb| cb(st.toGlfw(win), @intCast(i), getKeyScancodeSafe(@intCast(i)), K.GLFW_RELEASE, 0);
        }
    }
    for (0..win.mouseButtons.len) |i| {
        if (win.mouseButtons[i] == @as(u8, @intCast(K.GLFW_PRESS))) {
            win.mouseButtons[i] = @intCast(K.GLFW_RELEASE);
            if (win.callbacks.mouseButton) |cb| cb(st.toGlfw(win), @intCast(i), K.GLFW_RELEASE, 0);
        }
    }
}

fn getKeyScancodeSafe(key: c_int) c_int {
    if (key < 0 or key >= st.keydata.scancodes.len) return 0;
    return st.keydata.scancodes[@intCast(key)];
}

pub fn processEvent(ev: *const common.abi.H2CO3LauncherEvent) void {
    const win = st.pickEventWindow() orelse return;

    switch (ev.type) {
        common.abi.KeyPress => {
            const key = translateKey(ev.keycode);
            const mods = translateMods(ev.state);
            const plain = (mods & (K.GLFW_MOD_CONTROL | K.GLFW_MOD_ALT)) == 0;
            inputKey(win, key, ev.keycode, K.GLFW_PRESS, mods);
            if (ev.keychar > 0) {
                inputChar(win, @intCast(ev.keychar), mods, plain);
            }
        },
        common.abi.KeyRelease => {
            const key = translateKey(ev.keycode);
            const mods = translateMods(ev.state);
            inputKey(win, key, ev.keycode, K.GLFW_RELEASE, mods);
        },
        common.abi.KeyChar => {
            const mods = translateMods(ev.state);
            const plain = (mods & (K.GLFW_MOD_CONTROL | K.GLFW_MOD_ALT)) == 0;
            if (ev.keychar > 0) {
                inputChar(win, @intCast(ev.keychar), mods, plain);
            }
        },
        common.abi.ButtonPress => {
            const mods = translateMods(ev.state);
            if (ev.button == common.abi.Button1) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_1, K.GLFW_PRESS, mods);
            } else if (ev.button == common.abi.Button2) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_3, K.GLFW_PRESS, mods); // middle
            } else if (ev.button == common.abi.Button3) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_2, K.GLFW_PRESS, mods); // right
            } else if (ev.button == common.abi.Button4) {
                inputScroll(win, 0.0, 1.0);
            } else if (ev.button == common.abi.Button5) {
                inputScroll(win, 0.0, -1.0);
            } else if (ev.button == common.abi.Button6) {
                inputScroll(win, 1.0, 0.0);
            } else if (ev.button == common.abi.Button7) {
                inputScroll(win, -1.0, 0.0);
            } else {
                inputMouseClick(win, ev.button - common.abi.Button1 - 4, K.GLFW_PRESS, mods);
            }
        },
        common.abi.ButtonRelease => {
            const mods = translateMods(ev.state);
            if (ev.button == common.abi.Button1) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_1, K.GLFW_RELEASE, mods);
            } else if (ev.button == common.abi.Button2) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_3, K.GLFW_RELEASE, mods);
            } else if (ev.button == common.abi.Button3) {
                inputMouseClick(win, K.GLFW_MOUSE_BUTTON_2, K.GLFW_RELEASE, mods);
            } else if (ev.button > common.abi.Button7) {
                inputMouseClick(win, ev.button - common.abi.Button1 - 4, K.GLFW_RELEASE, mods);
            }
        },
        common.abi.MotionNotify => {
            const fx: f64 = @floatFromInt(ev.x);
            const fy: f64 = @floatFromInt(ev.y);
            const wx: f64 = @floatFromInt(win.warpCursorPosX);
            const wy: f64 = @floatFromInt(win.warpCursorPosY);
            if (fx != wx or fy != wy) {
                if (win.cursorMode == K.GLFW_CURSOR_DISABLED) {
                    if (st.G.disabled_cursor_window != win or win.rawMouseMotion != 0) {
                        win.lastCursorPosX = fx;
                        win.lastCursorPosY = fy;
                        return;
                    }
                    const dx = fx - win.lastCursorPosX;
                    const dy = fy - win.lastCursorPosY;
                    inputCursorPos(win, win.virtualCursorPosX + dx, win.virtualCursorPosY + dy);
                    win.cursorPosX = fx;
                    win.cursorPosY = fy;
                } else {
                    inputCursorPos(win, fx, fy);
                }
            } else if (win.cursorMode != K.GLFW_CURSOR_DISABLED) {
                if (win.virtualCursorPosX != fx or win.virtualCursorPosY != fy) {
                    win.virtualCursorPosX = fx;
                    win.virtualCursorPosY = fy;
                    if (win.callbacks.cursorPos) |cb| cb(st.toGlfw(win), fx, fy);
                }
            }
            win.lastCursorPosX = fx;
            win.lastCursorPosY = fy;
        },
        common.abi.ConfigureNotify => {
            if (ev.width > 0 and ev.height > 0 and (ev.width != win.width or ev.height != win.height)) {
                win.width = ev.width;
                win.height = ev.height;
                if (win.monitor) |mon| {
                    mon.currentMode.width = ev.width;
                    mon.currentMode.height = ev.height;
                    mon.modes[0].width = ev.width;
                    mon.modes[0].height = ev.height;
                } else if (st.G.monitor) |mon| {
                    mon.currentMode.width = ev.width;
                    mon.currentMode.height = ev.height;
                    mon.modes[0].width = ev.width;
                    mon.modes[0].height = ev.height;
                }
                if (win.callbacks.fbsize) |cb| cb(st.toGlfw(win), ev.width, ev.height);
                if (win.callbacks.size) |cb| cb(st.toGlfw(win), ev.width, ev.height);
            }
        },
        common.abi.H2CO3LauncherMessage => {
            if (ev.message == common.abi.CloseRequest) {
                win.shouldClose = K.GLFW_TRUE;
                if (win.callbacks.close) |cb| cb(st.toGlfw(win));
            }
        },
        else => {},
    }
}

pub fn handleEvents(timeout_ms: c_int) void {
    if (common.abi.h2co3LauncherWaitForEvent(timeout_ms) == 0) return;
    var ev: common.abi.H2CO3LauncherEvent = std.mem.zeroes(common.abi.H2CO3LauncherEvent);
    var count: usize = 0;
    while (common.abi.h2co3LauncherPollEvent(&ev) != 0) {
        processEvent(&ev);
        count += 1;
        if (count >= 65536) break;
        if (common.abi.h2co3LauncherWaitForEvent(0) == 0) break;
    }
}
