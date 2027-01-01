package org.lwjgl.glfw;

import java.lang.invoke.MethodHandles;

import org.lwjgl.system.Callback;
import org.lwjgl.system.CallbackI;
import org.lwjgl.system.NativeType;

import static org.lwjgl.system.APIUtil.apiCreateCIF;
import static org.lwjgl.system.libffi.LibFFI.ffi_type_pointer;
import static org.lwjgl.system.libffi.LibFFI.ffi_type_uint32;
import static org.lwjgl.system.libffi.LibFFI.ffi_type_void;

@FunctionalInterface
@NativeType("H2CO3LauncherInjectorfun")
public interface H2CO3LauncherInjectorCallbackI extends CallbackI {

    Callback.Descriptor DESCRIPTOR = new Callback.Descriptor(
            MethodHandles.lookup(),
            apiCreateCIF(ffi_type_void, ffi_type_pointer, ffi_type_uint32)
    );

    default Callback.Descriptor getDescriptor() {
        return DESCRIPTOR;
    }

    default void callback(long ret, long args) {
        invoke();
    }

    void invoke();

}
