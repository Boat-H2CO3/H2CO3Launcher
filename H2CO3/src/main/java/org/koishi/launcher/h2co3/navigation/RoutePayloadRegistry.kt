package org.koishi.launcher.h2co3.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Holds non-parcelable runtime route arguments and controllers (e.g. RemoteMod
 * selections, callbacks, active sessions) keyed by a random token that IS safe
 * to serialize into @Serializable Navigation Compose routes.
 *
 * Entries are released automatically when the owning NavBackStackEntry's
 * ViewModelStore is cleared (popped from back stack or host destroyed). During
 * saveState/restoreState tab switches the ViewModelStore is retained so payload
 * objects stay alive, matching previous tab stack caching semantics.
 */
class RoutePayloadRegistry {

    private class Holder(
        val value: Any?,
        val onDispose: (() -> Unit)?,
        val group: String?
    )

    private val entries = ConcurrentHashMap<String, Holder>()

    fun put(value: Any?, onDispose: (() -> Unit)? = null, group: String? = null): String {
        val key = UUID.randomUUID().toString()
        entries[key] = Holder(value, onDispose, group)
        return key
    }

    fun get(key: String): Any? = entries[key]?.value

    fun <T> getAs(key: String, clazz: Class<T>): T? {
        val value = entries[key]?.value ?: return null
        return if (clazz.isInstance(value)) clazz.cast(value) else null
    }

    fun size(): Int = entries.size

    /**
     * Atomically removes the entry and invokes its dispose callback at most once.
     * Returns true only for the call that actually removed the entry.
     */
    fun release(key: String): Boolean {
        val removed = entries.remove(key) ?: return false
        removed.onDispose?.invoke()
        return true
    }

    /**
     * Releases all entries belonging to [group] (atomically via conditional remove).
     * Returns the number of entries actually released by this call.
     */
    fun releaseGroup(group: String): Int {
        var released = 0
        for ((key, holder) in entries.entries) {
            if (holder.group == group && entries.remove(key, holder)) {
                holder.onDispose?.invoke()
                released++
            }
        }
        return released
    }

    fun clear() {
        entries.keys.toList().forEach { release(it) }
    }
}

/**
 * Ties a [RoutePayloadRegistry] entry to the nearest ViewModelStoreOwner, which
 * inside a Navigation Compose destination is that destination's NavBackStackEntry.
 */
class RoutePayloadHolderViewModel(
    private val registry: RoutePayloadRegistry,
    private val payloadKey: String
) : ViewModel() {

    override fun onCleared() {
        registry.release(payloadKey)
        super.onCleared()
    }

    class Factory(
        private val registry: RoutePayloadRegistry,
        private val payloadKey: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoutePayloadHolderViewModel(registry, payloadKey) as T
        }
    }
}

@Composable
fun <T> rememberRoutePayload(
    registry: RoutePayloadRegistry,
    key: String,
    clazz: Class<T>
): T? {
    viewModel<RoutePayloadHolderViewModel>(
        key = "route_payload_$key",
        factory = RoutePayloadHolderViewModel.Factory(registry, key)
    )
    // Always read live from the registry: if a group/dismissAll release removed
    // the payload while saved or on screen, recomposition must observe null so
    // the caller can pop the stale destination instead of reusing a disposed one.
    return registry.getAs(key, clazz)
}
