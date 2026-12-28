package io.github.danix29.irontier.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.BuildConfig
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.social.QrImage
import io.github.danix29.irontier.presentation.social.shareText

/** One address for everyone: the page there offers the APK to an Android phone and the web app to an iPhone. */
internal const val APP_LINK = BuildConfig.API_URL + "/"

/** The code is drawn on the phone, so showing it needs no connection. */
@Composable
fun ShareAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val message = stringResource(R.string.share_app_message, APP_LINK)
    IronScreen(
        title = stringResource(R.string.share_app),
        onBack = onBack,
        actions = { MainButton(stringResource(R.string.share_app_link), { shareText(context, message) }) },
    ) {
        item { Text(stringResource(R.string.share_app_text), style = MaterialTheme.typography.bodyLarge) }
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                QrImage(APP_LINK, stringResource(R.string.share_app_qr), Modifier.widthIn(max = 280.dp))
            }
        }
        item { Hint(APP_LINK) }
        item { Hint(stringResource(R.string.share_app_detail)) }
    }
}
