package com.aheggy.tvremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.tv.isSameTvAs

// "Your TVs": every saved TV. Tap one to switch to it; Edit to rename or delete it.
@Composable
fun SavedTvList(
    saved: List<SavedTv>,
    current: SavedTv?,
    onPick: (SavedTv) -> Unit,
    onRename: (SavedTv, String) -> Unit,
    onDelete: (SavedTv) -> Unit,
) {
    // Which TV the edit window is open for (null = closed).
    var editing by remember { mutableStateOf<SavedTv?>(null) }

    Text("Your TVs", style = MaterialTheme.typography.titleMedium)
    saved.forEach { tv ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onPick(tv) }, modifier = Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth()) {
                    Text(displayName(tv), style = MaterialTheme.typography.titleSmall)
                    val nowUsing = current?.isSameTvAs(tv) == true
                    Text(
                        if (nowUsing) "${tv.ipAddress} · Now using" else tv.ipAddress,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            TextButton(onClick = { editing = tv }) { Text("Edit") }
        }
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
