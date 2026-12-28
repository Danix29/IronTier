package io.github.danix29.irontier.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.theme.IronColors

/**
 * Frame of every screen: a scrolling body above and the actions fixed at the bottom, within reach of the thumb.
 *
 * @param isTopLevel true when the navigation bar below already covers the system inset.
 */
@Composable
fun IronScreen(
    modifier: Modifier = Modifier,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    isTopLevel: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    headerAction: @Composable () -> Unit = {},
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Column(modifier.fillMaxSize().windowInsetsPadding(sides)) {
        if (title != null) ScreenHeader(title, onBack, headerAction)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            listState,
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (isTopLevel) Modifier else Modifier.windowInsetsPadding(bottom))
                .padding(horizontal = ScreenPadding)
                .padding(top = if (actions == null) 0.dp else 12.dp, bottom = if (actions == null) 0.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            actions?.invoke(this)
        }
    }
}

/** A panel that comes up from the bottom, closed by dragging it down or touching outside. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IronSheet(onDismiss: () -> Unit, content: LazyListScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = IronColors.Raised,
        dragHandle = null,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) ScreenPadding else 8.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconAction(IronIcons.Back, stringResource(R.string.back), onBack)
        Text(
            title,
            Modifier.weight(1f).padding(vertical = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        action()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = IronColors.ChalkMuted, textAlign: TextAlign? = null) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = textAlign)
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = IronColors.ChalkMuted)
    }
}
