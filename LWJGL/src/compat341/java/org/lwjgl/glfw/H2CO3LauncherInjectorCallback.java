package org.lwjgl.glfw;

import org.jspecify.annotations.Nullable;
import org.lwjgl.system.Callback;

import static org.lwjgl.system.MemoryUtil.NULL;

public abstract class H2CO3LauncherInjectorCallback extends Callback implements H2CO3LauncherInjectorCallbackI {

    protected H2CO3LauncherInjectorCallback() {
        super(DESCRIPTOR);
    }

    H2CO3LauncherInjectorCallback(long functionPointer) {
        super(functionPointer);
    }

    public static H2CO3LauncherInjectorCallback create(long functionPointer) {
        H2CO3LauncherInjectorCallbackI instance = Callback.get(functionPointer);
        return instance instanceof H2CO3LauncherInjectorCallback
                ? (H2CO3LauncherInjectorCallback) instance
                : new Container(functionPointer, instance);
    }

    @Nullable
    public static H2CO3LauncherInjectorCallback createSafe(long functionPointer) {
        return functionPointer == NULL ? null : create(functionPointer);
    }

    public static H2CO3LauncherInjectorCallback create(H2CO3LauncherInjectorCallbackI instance) {
        return instance instanceof H2CO3LauncherInjectorCallback
                ? (H2CO3LauncherInjectorCallback) instance
                : new Container(instance.address(), instance);
    }

    private static final class Container extends H2CO3LauncherInjectorCallback {

        private final H2CO3LauncherInjectorCallbackI delegate;

        Container(long functionPointer, H2CO3LauncherInjectorCallbackI delegate) {
            super(functionPointer);
            this.delegate = delegate;
        }

        @Override
        public void invoke() {
            delegate.invoke();
        }
    }
}
