package io.github.danix29.irontier.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.theme.IronTierTheme

/** Root composable. The navigation graph replaces this placeholder in phase 4. */
@Composable
fun IronTierApp(modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Preview
@Composable
private fun IronTierAppPreview() {
    IronTierTheme { IronTierApp() }
}
