package com.aheggy.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.R
import com.aheggy.tvremote.ui.theme.RemoteColors
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.tv.isSameTvAs

// "Your TVs": every saved TV, then an "Add TV" row. Tap a TV to switch to it; Edit to rename or delete it.
// isOnline: is this TV on the Wi-Fi right now (connected, or seen by the last scan)?
@Composable
fun SavedTvList(
    saved: List<SavedTv>,
    current: SavedTv?,
    isOnline: (SavedTv) -> Boolean,
    onPick: (SavedTv) -> Unit,
    onRename: (SavedTv, String) -> Unit,
    onDelete: (SavedTv) -> Unit,
    onAddTv: () -> Unit,
) {
    // Which TV the edit window is open for (null = closed).
    var editing by remember { mutableStateOf<SavedTv?>(null) }

    Text("Your TVs", style = MaterialTheme.typography.titleMedium)
    saved.forEach { tv ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onPick(tv) }
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Online dot: green = on the Wi-Fi now, gray = not seen.
            val online = isOnline(tv)
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(if (online) RemoteColors.Connected else MaterialTheme.colorScheme.outline)
                    .semantics { contentDescription = if (online) "Online" else "Not found on the Wi-Fi" }
            )
            Column(Modifier.weight(1f)) {
                Text(displayName(tv), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(brandName(tv.brand), style = MaterialTheme.typography.bodySmall)
            }
            // A check on the TV in use now.
            if (current?.isSameTvAs(tv) == true) {
                Icon(
                    painterResource(R.drawable.ic_check), "Now using",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)
                )
            }
            TextButton(onClick = { editing = tv }) { Text("Edit") }
        }
    }
    // "Add TV": opens the list of TVs found on the Wi-Fi.
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onAddTv)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(painterResource(R.drawable.ic_add), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text("Add TV", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }

    editing?.let { tv ->
        EditTvDialog(
            tv = tv,
            onRename = { name -> onRename(tv, name); editing = null },
            onDelete = { onDelete(tv); editing = null },
            onDismiss = { editing = null },
        )
    }
}

// The name we show: what the user called it, or the brand if it has no name yet.
fun displayName(tv: SavedTv): String = tv.name.ifBlank { brandName(tv.brand) }

fun brandName(brand: TvBrand): String = when (brand) {
    TvBrand.LG -> "LG TV"
    TvBrand.SAMSUNG -> "Samsung TV"
    TvBrand.GOOGLE_TV -> "Google TV"
}

// A small window to rename a TV, or delete it (with an "are you sure?" first).
@Composable
private fun EditTvDialog(tv: SavedTv, onRename: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(displayName(tv)) }
    var confirmingDelete by remember { mutableStateOf(false) }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete ${displayName(tv)}?") },
            text = { Text("The app will forget this TV. To add it again, you'll need to accept on the TV again.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("Keep") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit TV") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                placeholder = { Text("Living room") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { confirmingDelete = true }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
