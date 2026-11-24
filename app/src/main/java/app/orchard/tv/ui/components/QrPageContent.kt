package app.orchard.tv.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

/** Shared content geometry inside the 450dp Control Center glass panel. */
@Composable
internal fun QrPageContent(
    title: String,
    address: String? = null,
    hint: String,
    code: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().height(354.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(title, style = Type.Title.copy(textAlign = TextAlign.Center), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) { code() }
        Spacer(Modifier.height(12.dp))
        address?.let {
            BasicText(it, style = Type.Body.copy(textAlign = TextAlign.Center), maxLines = 1,
                modifier = Modifier.fillMaxWidth(), overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        BasicText(hint, style = Type.Caption.copy(color = Palette.SecondaryLabel, textAlign = TextAlign.Center),
            modifier = Modifier.width(300.dp), maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
