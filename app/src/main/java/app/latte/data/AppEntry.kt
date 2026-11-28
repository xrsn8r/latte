package app.latte.data

import android.content.ComponentName
import android.os.UserHandle
import androidx.compose.runtime.Immutable

/** A launchable activity, possibly in a work profile. [key] is stable across launches. */
@Immutable
data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val isWorkProfile: Boolean,
    val category: LibraryCategory,
    val firstInstallTime: Long,
)
