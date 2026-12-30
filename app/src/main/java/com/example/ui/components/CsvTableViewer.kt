package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.engine.TextFormatParsers

@Composable
fun CsvTableViewer(
    csvContent: String,
    editable: Boolean,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(csvContent) { TextFormatParsers.parseCsv(csvContent) }
    val colCount = remember(rows) { rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 3 }
    val hScroll = rememberScrollState()
    var editingCell by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        if (editable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${rows.size} rows · $colCount columns · Tap any cell to edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        val next = rows.toMutableList()
                        next.add(List(colCount) { "" })
                        onContentChange(TextFormatParsers.serializeCsv(next))
                    },
                    modifier = Modifier.testTag("csv_add_row_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Row")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (rows.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("This CSV table is empty", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onContentChange("Column 1,Column 2,Column 3\n,,\n")
                    },
                ) {
                    Text("Create starter columns")
                }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            itemsIndexed(rows) { rowIdx, row ->
                val isHeader = rowIdx == 0
                Surface(
                    color = if (isHeader) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else if (rowIdx % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(hScroll)
                            .defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (colIdx in 0 until colCount) {
                            val value = row.getOrNull(colIdx).orEmpty()
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(enabled = editable) {
                                        editingCell = Triple(rowIdx, colIdx, value)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = value.ifEmpty { if (isHeader) "Col ${colIdx + 1}" else "—" },
                                    style = if (isHeader) {
                                        MaterialTheme.typography.labelLarge
                                    } else {
                                        MaterialTheme.typography.bodySmall
                                    },
                                    fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (value.isEmpty() && !isHeader) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (editable && !isHeader) {
                            IconButton(
                                onClick = {
                                    val next = rows.toMutableList()
                                    if (rowIdx in next.indices) {
                                        next.removeAt(rowIdx)
                                        onContentChange(TextFormatParsers.serializeCsv(next))
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete row ${rowIdx + 1}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    editingCell?.let { (rIdx, cIdx, current) ->
        var value by remember(rIdx, cIdx) { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { editingCell = null },
            title = {
                Text(
                    text = if (rIdx == 0) "Edit column header" else "Edit cell (Row ${rIdx + 1}, Col ${cIdx + 1})",
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = rows.mapIndexed { idx, row ->
                            if (idx != rIdx) {
                                row
                            } else {
                                val padded = row.toMutableList()
                                while (padded.size < colCount) padded.add("")
                                padded[cIdx] = value
                                padded
                            }
                        }
                        onContentChange(TextFormatParsers.serializeCsv(updated))
                        editingCell = null
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCell = null }) { Text("Cancel") }
            },
        )
    }
}
