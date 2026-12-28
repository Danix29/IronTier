@file:Suppress("PackageDirectoryMismatch")

package androidx.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** One thing at a time, as in the browser and as on the main thread of Android. */
internal val MainThread = Dispatchers.Default.limitedParallelism(1)

/** The view models of the app run unchanged on these. Whoever creates one has to [clear] it. */
abstract class ViewModel {
    internal val scope = CoroutineScope(SupervisorJob() + MainThread)

    fun clear() = scope.cancel()
}

val ViewModel.viewModelScope: CoroutineScope get() = scope

class SavedStateHandle(val destination: Any)
