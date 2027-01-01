package tr.rascal.films.bUI

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class bUIOption(
    val value: String,
    val label: String,
    val sub: String = "",
)

/** Reusable flat ModalBottomSheet container with zero hard borders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun bUIBottomSheetModal(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = bUITheme.Colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = c.Surface1,
        contentColor = c.TextPrimary,
        scrimColor = c.Overlay,
        shape = RoundedCornerShape(topStart = bUIRadius.Xl, topEnd = bUIRadius.Xl),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(bUIRadius.Pill))
                    .background(c.Surface3),
            )
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = c.TextPrimary,
                    style = bUITheme.Type.Title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                bUIIconCircle(
                    icon = bUIIcons.Close,
                    onClick = onDismissRequest,
                    contentDescription = "Kapat",
                    sizeDp = 34,
                    iconSizeDp = 16,
                )
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

/** Strokeless custom selector backed by bUIBottomSheetModal. */
@Composable
fun bUISelect(
    title: String,
    options: List<bUIOption>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Seçin",
    searchable: Boolean = false,
    allowCustom: Boolean = false,
    background: Color = bUITheme.Colors.Surface2,
) {
    val c = bUITheme.Colors
    var open by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.value == selectedValue }
    val displayText = selected?.label ?: selectedValue.ifBlank { placeholder }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(bUIRadius.Md))
            .background(background)
            .clickable { open = true }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayText,
            color = if (selectedValue.isBlank()) c.TextDim else c.TextPrimary,
            style = bUITheme.Type.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = bUIIcons.ChevronDown,
            contentDescription = null,
            tint = c.TextMuted,
            modifier = Modifier.size(16.dp),
        )
    }

    if (open) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(query, options) {
            if (query.isBlank()) {
                options
            } else {
                options.filter {
                    it.label.contains(query, ignoreCase = true) ||
                        it.sub.contains(query, ignoreCase = true) ||
                        it.value.contains(query, ignoreCase = true)
                }
            }
        }

        bUIBottomSheetModal(
            title = title,
            onDismissRequest = { open = false },
        ) {
            if (searchable || options.size >= 6 || allowCustom) {
                bUIInput(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (allowCustom) "Ara veya özel değer gir..." else "Ara...",
                    leadingIcon = bUIIcons.Search,
                    pill = true,
                    background = c.Surface2,
                )
                Spacer(Modifier.height(10.dp))
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (
                    allowCustom &&
                    query.isNotBlank() &&
                    filtered.none { it.label.equals(query.trim(), ignoreCase = true) }
                ) {
                    item(key = "__custom__") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(bUIRadius.Md))
                                .background(c.OkSoft)
                                .clickable {
                                    onSelect(query.trim())
                                    open = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "\"${query.trim()}\" olarak kullan",
                                color = c.OkText,
                                style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }

                items(filtered, key = { it.value }) { opt ->
                    val active = opt.value == selectedValue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bUIRadius.Md))
                            .background(if (active) c.AccentSoft else Color.Transparent)
                            .clickable {
                                onSelect(opt.value)
                                open = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.label,
                                color = if (active) c.AccentText else c.TextPrimary,
                                style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (opt.sub.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = opt.sub,
                                    color = c.TextMuted,
                                    style = bUITheme.Type.Caption,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (active) {
                            Icon(
                                imageVector = bUIIcons.Check,
                                contentDescription = null,
                                tint = c.AccentText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
