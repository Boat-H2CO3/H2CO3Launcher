package com.mio.device

import androidx.annotation.Keep
import com.mio.plugin.DriverPlugin
import org.koishi.launcher.h2co3core.util.Logging
import java.io.File
import java.util.logging.Level

private const val VulkanTag = "VulkanChecker"

/**
 * 设备原始 Vulkan 支持情况。字段顺序与构造签名必须与 native `vulkan_check` 的 JNI 约定一致：
 * (IIILjava/util/List;Ljava/util/Map;Z)V。
 */
@Keep
data class VulkanCapabilities(
    val apiVersionMajor: Int,
    val apiVersionMinor: Int,
    val apiVersionPatch: Int,
    val extensions: List<String>,
    val features: Map<String, Boolean>,
    val usedCustomDriver: Boolean = false
) {
    val versionString: String
        get() = "$apiVersionMajor.$apiVersionMinor.$apiVersionPatch"

    val isVersionSupported: Boolean
        get() = apiVersionMajor > 1 || (apiVersionMajor == 1 && apiVersionMinor >= 2)
}

@Keep
fun interface VulkanLogCallback {
    fun log(level: String, message: String)
}

/**
 * [libvulkan_check.so] 的 Kotlin 封装。类名与包名不可改：native 侧按 `com/mio/device/VulkanChecker`
 * 查找静态 native 方法。首次访问本对象时才会加载原生库（其构造阶段会初始化 linker 命名空间绕过）。
 */
@Keep
object VulkanChecker {
    init {
        try {
            System.loadLibrary("vulkan_check")
            nativeSetLogCallback { level, msg ->
                when (level) {
                    "INFO" -> Logging.LOG.info("$VulkanTag: $msg")
                    "WARN" -> Logging.LOG.warning("$VulkanTag: $msg")
                    else -> Logging.LOG.log(Level.WARNING, "$VulkanTag: $msg")
                }
            }
        } catch (e: UnsatisfiedLinkError) {
            Logging.LOG.log(Level.WARNING, "$VulkanTag: Failed to load vulkan_check library", e)
        }
    }

    /**
     * 查询设备 Vulkan 支持情况。`useCustomDriver` 为 true 时经 liblinkerhook 加载 `driverPath/driverLib`
     * 声明的自定义驱动（GPU 家族门控用 `driverGpu`：adreno/mali/any）；初始化失败或不支持时返回 null。
     */
    fun checkCapabilities(
        useCustomDriver: Boolean,
        driverPath: String? = null,
        driverLib: String? = null,
        driverGpu: String? = null,
        cacheDir: File? = null
    ): VulkanCapabilities? {
        return try {
            cacheDir?.mkdirs()
            nativeCheckVulkan(
                useCustomDriver,
                driverPath,
                driverLib,
                driverGpu,
                cacheDir?.absolutePath
            )
        } catch (e: UnsatisfiedLinkError) {
            Logging.LOG.log(Level.WARNING, "$VulkanTag: Native library or method not found", e)
            null
        } catch (e: Exception) {
            Logging.LOG.log(Level.WARNING, "$VulkanTag: Native check failed", e)
            null
        } finally {
            cacheDir?.deleteRecursively()
        }
    }

    /**
     * FCL 兼容重载：[useCustomDriver] 时经 liblinkerhook 加载 [driver] 声明的自定义驱动
     * （目录 [DriverPlugin.Driver.path] 下的 [DriverPlugin.Driver.lib]，GPU 家族门控用
     * [DriverPlugin.Driver.gpu]）。委托到既有的标量参数版本，native 约定不变。
     */
    fun checkCapabilities(
        useCustomDriver: Boolean,
        driver: DriverPlugin.Driver?,
        cacheDir: File?
    ): VulkanCapabilities? {
        return checkCapabilities(
            useCustomDriver,
            driver?.path,
            driver?.lib,
            driver?.gpu,
            cacheDir
        )
    }

    @JvmStatic
    private external fun nativeSetLogCallback(callback: VulkanLogCallback)

    @JvmStatic
    private external fun nativeCheckVulkan(
        useCustomDriver: Boolean,
        driverPath: String?,
        driverLib: String?,
        driverGpu: String?,
        cacheDir: String?
    ): VulkanCapabilities?
}
