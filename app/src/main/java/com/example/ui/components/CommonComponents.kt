package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerWithStats
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.BillWithCustomer
import com.example.domain.FinancialMath
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.GreenContainer
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.RadiusTokens
import com.example.ui.theme.RedContainer
import com.example.ui.theme.SpacingTokens
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.tabular

@Composable
fun LuxuryCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(RadiusTokens.md)
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) 0.985f else 1f,
            animationSpec = tween(durationMillis = MotionTokens.FastDuration, easing = MotionTokens.StandardEasing),
            label = "card_press_scale"
        )
        val animatedBorder by animateColorAsState(
            targetValue = if (isPressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else borderColor,
            animationSpec = tween(durationMillis = MotionTokens.FastDuration),
            label = "card_border"
        )
        Card(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, animatedBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, borderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content
        )
    }
}

@Composable
fun InsetPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(RadiusTokens.sm)
    ) {
        Column(content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val compact = maxWidth < 380.dp
        if (compact && trailingContent != null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                trailingContent()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(SpacingTokens.sm))
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun SearchInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = {
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(MotionTokens.FastDuration)),
                exit = fadeOut(tween(MotionTokens.FastDuration))
            ) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(RadiusTokens.sm),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        modifier = modifier.fillMaxWidth()
    )
}

data class StatStripItem(
    val label: String,
    val value: String,
    val valueColor: Color? = null
)

@Composable
fun CompactStatStrip(
    items: List<StatStripItem>,
    modifier: Modifier = Modifier
) {
    LuxuryCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    AnimatedContent(
                        targetState = item.value,
                        transitionSpec = {
                            fadeIn(tween(MotionTokens.FastDuration)) togetherWith
                                fadeOut(tween(MotionTokens.FastDuration))
                        },
                        label = "stat_strip_value_$index"
                    ) { targetValue ->
                        Text(
                            text = targetValue,
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = item.valueColor ?: MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (index < items.lastIndex) {
                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
fun KpiMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    LuxuryCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    fadeIn(tween(MotionTokens.FastDuration)) togetherWith
                        fadeOut(tween(MotionTokens.FastDuration))
                },
                label = "kpi_value"
            ) { animatedValue ->
                Text(
                    text = animatedValue,
                    style = MaterialTheme.typography.titleLarge.tabular().copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SemanticBadge(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    val bg by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = tween(MotionTokens.FastDuration),
        label = "badge_bg"
    )
    val fg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(MotionTokens.FastDuration),
        label = "badge_fg"
    )
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(fg)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatusPill(
    statusCode: String,
    modifier: Modifier = Modifier
) {
    val status = PaymentStatus.fromCode(statusCode)
    val (bg, fg) = when (status) {
        PaymentStatus.PAID -> GreenContainer to MutedGreen
        PaymentStatus.PARTIALLY_PAID -> AmberContainer to WarmAmber
        PaymentStatus.UNPAID -> RedContainer to MutedRed
    }
    SemanticBadge(
        label = status.label,
        backgroundColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun MonogramAvatar(
    name: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val initials = remember(name) {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.isEmpty() -> "JD"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    LuxuryCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun FeedbackBanner(
    message: String?,
    isError: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(MotionTokens.StandardDuration)) + expandVertically(tween(MotionTokens.StandardDuration)),
        exit = fadeOut(tween(MotionTokens.FastDuration)) + shrinkVertically(tween(MotionTokens.FastDuration)),
        modifier = modifier
    ) {
        val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
        val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
        val iconTint = if (isError) MaterialTheme.colorScheme.error else MutedGreen

        Surface(
            color = bg,
            shape = RoundedCornerShape(RadiusTokens.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                    contentDescription = if (isError) "Error" else "Success",
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
                if (onDismiss != null) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Dismiss", style = MaterialTheme.typography.labelMedium, color = fg)
                    }
                }
            }
        }
    }
}

/**
 * Adaptive modal surface: renders a spacious bottom sheet on phones (< 600dp) and
 * a well-proportioned centered dialog on tablets (>= 600dp).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveModalContainer(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isCompact = screenWidthDp < 600

    if (isCompact) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    content = content
                )
                if (footer != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    footer()
                }
            }
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(min = 420.dp, max = 560.dp)
                    .heightIn(max = 680.dp)
                    .imePadding(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        content = content
                    )
                    if (footer != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(14.dp))
                        footer()
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerFormDialog(
    existingCustomer: CustomerEntity? = null,
    onDismiss: () -> Unit,
    onSave: (
        shopName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstNumber: String,
        openingBalanceInput: String,
        notes: String
    ) -> Unit
) {
    var shopName by remember(existingCustomer) { mutableStateOf(existingCustomer?.shopName ?: "") }
    var ownerName by remember(existingCustomer) { mutableStateOf(existingCustomer?.ownerName ?: "") }
    var phone by remember(existingCustomer) { mutableStateOf(existingCustomer?.phone ?: "") }
    var address by remember(existingCustomer) { mutableStateOf(existingCustomer?.address ?: "") }
    var gstNumber by remember(existingCustomer) { mutableStateOf(existingCustomer?.gstNumber ?: "") }
    var openingBalance by remember(existingCustomer) {
        mutableStateOf(
            if (existingCustomer != null && existingCustomer.openingBalancePaise != 0L) {
                FinancialMath.paiseToPlainRupeesString(existingCustomer.openingBalancePaise)
            } else "0"
        )
    }
    var notes by remember(existingCustomer) { mutableStateOf(existingCustomer?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AdaptiveModalContainer(
        title = if (existingCustomer == null) "Add Retailer Customer" else "Edit ${existingCustomer.displayCustomerId}",
        subtitle = "Wholesale account & opening ledger details",
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            shopName.isBlank() -> errorMsg = "Shop Name is required."
                            ownerName.isBlank() -> errorMsg = "Owner Name is required."
                            phone.isBlank() -> errorMsg = "Mobile Number is required."
                            FinancialMath.parseRupeesToPaise(openingBalance, allowNegative = true) == null ->
                                errorMsg = "Enter a valid Opening Balance."
                            else -> {
                                onSave(shopName, ownerName, phone, address, gstNumber, openingBalance, notes)
                            }
                        }
                    },
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_customer_button")
                ) {
                    Text("Save Customer")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FeedbackBanner(message = errorMsg, isError = true)

            OutlinedTextField(
                value = shopName,
                onValueChange = { shopName = it; errorMsg = null },
                label = { Text("Shop Name *") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_shop_name_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it; errorMsg = null },
                    label = { Text("Owner Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_owner_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; errorMsg = null },
                    label = { Text("Mobile *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_phone_input")
                )
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Shop Address") },
                maxLines = 2,
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = gstNumber,
                    onValueChange = { gstNumber = it.uppercase() },
                    label = { Text("GSTIN (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = openingBalance,
                    onValueChange = { openingBalance = it },
                    label = { Text("Opening Bal (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Account Notes") },
                maxLines = 2,
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentDialog(
    customers: List<CustomerWithStats>,
    openBills: List<BillWithCustomer>,
    preselectedCustomerId: Long? = null,
    preselectedBillId: Long? = null,
    currencySymbol: String = "₹",
    onDismiss: () -> Unit,
    onConfirm: (
        customerId: Long,
        billId: Long?,
        amountPaise: Long,
        method: PaymentMethod,
        dateMillis: Long,
        notes: String
    ) -> Unit
) {
    var selectedCustomerId by remember(preselectedCustomerId) {
        mutableStateOf(preselectedCustomerId ?: customers.firstOrNull()?.customer?.id)
    }
    var selectedBillId by remember(preselectedBillId) { mutableStateOf(preselectedBillId) }
    var customerExpanded by remember { mutableStateOf(false) }
    var billExpanded by remember { mutableStateOf(false) }
    var methodExpanded by remember { mutableStateOf(false) }

    val matchingBills = remember(selectedCustomerId, openBills) {
        openBills.filter { it.bill.customerId == selectedCustomerId }
    }
    val initialAmount = remember(preselectedBillId, openBills) {
        val bill = openBills.firstOrNull { it.bill.id == preselectedBillId }
        if (bill != null && bill.bill.remainingBalancePaise > 0L) {
            FinancialMath.paiseToPlainRupeesString(bill.bill.remainingBalancePaise)
        } else ""
    }
    var amountInput by remember { mutableStateOf(initialAmount) }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedCustomerObj = customers.firstOrNull { it.customer.id == selectedCustomerId }
    val selectedBillObj = matchingBills.firstOrNull { it.bill.id == selectedBillId }
    val suggestedPayablePaise = selectedBillObj?.bill?.remainingBalancePaise
        ?: selectedCustomerObj?.outstandingPaise?.takeIf { it > 0L }

    AdaptiveModalContainer(
        title = "Record Payment",
        subtitle = "Settle against a specific bill or retailer ledger",
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val custId = selectedCustomerId
                        val paise = FinancialMath.parseRupeesToPaise(amountInput)
                        when {
                            custId == null -> errorMsg = "Select a customer."
                            paise == null || paise <= 0L -> errorMsg = "Enter a valid payment amount (> 0)."
                            else -> onConfirm(custId, selectedBillId, paise, method, System.currentTimeMillis(), notes)
                        }
                    },
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("confirm_record_payment_button")
                ) {
                    Text("Save Payment")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FeedbackBanner(message = errorMsg, isError = true)

            ExposedDropdownMenuBox(
                expanded = customerExpanded,
                onExpandedChange = { if (preselectedCustomerId == null) customerExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedCustomerObj?.let {
                        "${it.customer.shopName} (Bal: ${FinancialMath.formatInr(it.outstandingPaise, currencySymbol)})"
                    } ?: "Select Customer",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Retailer Customer") },
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    trailingIcon = {
                        if (preselectedCustomerId == null) {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = customerExpanded,
                    onDismissRequest = { customerExpanded = false }
                ) {
                    customers.forEach { c ->
                        DropdownMenuItem(
                            text = {
                                Text("${c.customer.shopName} • ${FinancialMath.formatInr(c.outstandingPaise, currencySymbol)}")
                            },
                            onClick = {
                                selectedCustomerId = c.customer.id
                                selectedBillId = null
                                customerExpanded = false
                            }
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = billExpanded,
                onExpandedChange = { if (preselectedBillId == null) billExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedBillObj?.let {
                        "${it.bill.billNumber} (Due: ${FinancialMath.formatInr(it.bill.remainingBalancePaise, currencySymbol)})"
                    } ?: "General On-Account Payment",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Link to Bill (Optional)") },
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    trailingIcon = {
                        if (preselectedBillId == null) {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = billExpanded)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = billExpanded,
                    onDismissRequest = { billExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("General On-Account Payment") },
                        onClick = {
                            selectedBillId = null
                            billExpanded = false
                        }
                    )
                    matchingBills.forEach { b ->
                        DropdownMenuItem(
                            text = {
                                Text("${b.bill.billNumber} • Due ${FinancialMath.formatInr(b.bill.remainingBalancePaise, currencySymbol)}")
                            },
                            onClick = {
                                selectedBillId = b.bill.id
                                if (amountInput.isBlank()) {
                                    amountInput = FinancialMath.paiseToPlainRupeesString(b.bill.remainingBalancePaise)
                                }
                                billExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it; errorMsg = null },
                label = { Text("Amount Received ($currencySymbol) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(RadiusTokens.sm),
                trailingIcon = if (suggestedPayablePaise != null && suggestedPayablePaise > 0L) {
                    {
                        TextButton(
                            onClick = {
                                amountInput = FinancialMath.paiseToPlainRupeesString(suggestedPayablePaise)
                                errorMsg = null
                            }
                        ) {
                            Text("Fill Due", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("record_payment_amount_input")
            )

            ExposedDropdownMenuBox(
                expanded = methodExpanded,
                onExpandedChange = { methodExpanded = it }
            ) {
                OutlinedTextField(
                    value = method.label,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Payment Method") },
                    shape = RoundedCornerShape(RadiusTokens.sm),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = methodExpanded,
                    onDismissRequest = { methodExpanded = false }
                ) {
                    PaymentMethod.entries.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.label) },
                            onClick = {
                                method = m
                                methodExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Payment Notes (Optional)") },
                maxLines = 2,
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ConfirmDeleteBillDialog(
    billNumber: String,
    linkedInventoryCount: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (restoreLinkedInventory: Boolean) -> Unit
) {
    var restoreInventory by remember(billNumber, linkedInventoryCount) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Warning",
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Delete Bill $billNumber?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "This finalized bill, its items, and any payments linked directly to this bill will be permanently removed. This cannot be undone."
                )
                if (linkedInventoryCount > 0) {
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = restoreInventory,
                                onCheckedChange = { restoreInventory = it },
                                modifier = Modifier.testTag("restore_inventory_checkbox")
                            )
                            Text(
                                text = "Restore $linkedInventoryCount linked inventory item(s) back to Available",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(restoreInventory) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_delete_bill_button")
            ) {
                Text("Delete Bill")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(RadiusTokens.sm),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Keep Bill")
            }
        }
    )
}
