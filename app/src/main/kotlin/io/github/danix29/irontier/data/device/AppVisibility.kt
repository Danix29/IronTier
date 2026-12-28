package io.github.danix29.irontier.data.device

import javax.inject.Inject
import javax.inject.Singleton

/** Whether the user is looking at the app. Written by the only activity. */
@Singleton
class AppVisibility @Inject constructor() {
    @Volatile
    var isVisible: Boolean = false
}
