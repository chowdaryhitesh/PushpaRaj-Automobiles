package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import com.example.util.MediaHelper
import com.example.util.PdfDocumentGenerator
import java.io.File

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = modifier
        .fillMaxWidth()
        .shadow(elevation = 1.5.dp, shape = RoundedCornerShape(16.dp), ambientColor = DeepNavy.copy(alpha = 0.08f))
        .clip(RoundedCornerShape(16.dp))
        .background(PureWhite)
        .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Column(
        modifier = cardModifier.padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = CharcoalText
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedSteelBlue
                )
            }
        }
    }
}

@Composable
fun IosTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(
        color = PureWhite,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_bar_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = DeepNavy
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = DeepNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
            HorizontalDivider(thickness = 1.dp, color = BorderHairline)
        }
    }
}

data class NavTabItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val badgeCount: Int = 0
)

@Composable
fun IosBottomNavBar(
    items: List<NavTabItem>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    Surface(
        color = PureWhite.copy(alpha = 0.98f),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = BorderHairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    val tint = if (selected) DeepNavy else SlateMuted
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(item.id) }
                            .padding(vertical = 6.dp)
                            .testTag("nav_tab_${item.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MutedBlueSoft else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.icon,
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 2.dp, y = (-2).dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(SoftRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 9) "9+" else "${item.badgeCount}",
                                        color = PureWhite,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IosSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PureWhite)
            .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "Search",
            tint = SlateMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = CharcoalText),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input")
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear search",
                    tint = SlateMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

fun statusColors(status: JobStatus): Pair<Color, Color> = when (status) {
    JobStatus.ASSIGNED -> SoftSlate to SoftSlateBg
    JobStatus.INSPECTION -> SoftIndigo to SoftIndigoBg
    JobStatus.WAITING_FOR_APPROVAL -> SoftAmber to SoftAmberBg
    JobStatus.REPAIR_IN_PROGRESS -> MutedSteelBlue to MutedBlueSoft
    JobStatus.WAITING_FOR_PARTS -> SoftPurple to SoftPurpleBg
    JobStatus.REPAIR_COMPLETED -> SoftTeal to SoftTealBg
    JobStatus.READY_FOR_DELIVERY -> SoftGreen to SoftGreenBg
    JobStatus.DELIVERED -> DeepNavy to MutedBlueSoft
    JobStatus.CANCELLED -> SoftRed to SoftRedBg
}

@Composable
fun StatusPill(
    text: String,
    fgColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = fgColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun JobStatusBadge(status: JobStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = statusColors(status)
    StatusPill(text = status.label, fgColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun ApprovalBadge(status: ApprovalStatus) {
    val (fg, bg) = when (status) {
        ApprovalStatus.APPROVED -> SoftGreen to SoftGreenBg
        ApprovalStatus.PENDING -> SoftAmber to SoftAmberBg
        ApprovalStatus.REJECTED -> SoftRed to SoftRedBg
        ApprovalStatus.REVISION_REQUESTED -> SoftPurple to SoftPurpleBg
    }
    StatusPill(text = status.label, fgColor = fg, bgColor = bg)
}

@Composable
fun PaymentStatusBadge(status: PaymentStatus) {
    val (fg, bg) = when (status) {
        PaymentStatus.PAID -> SoftGreen to SoftGreenBg
        PaymentStatus.PARTIALLY_PAID -> SoftAmber to SoftAmberBg
        PaymentStatus.UNPAID -> SoftRed to SoftRedBg
    }
    StatusPill(text = status.label, fgColor = fg, bgColor = bg)
}

@Composable
fun KpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color = DeepNavy,
    accentBg: Color = MutedBlueSoft,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = CharcoalText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CallPhoneButton(
    phoneNumber: String,
    label: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (label != null) {
        OutlinedButton(
            onClick = { MediaHelper.openPhoneDialer(context, phoneNumber) },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MutedSteelBlue.copy(alpha = 0.4f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MutedSteelBlue),
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            Icon(Icons.Default.Phone, contentDescription = "Call", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        FilledTonalIconButton(
            onClick = { MediaHelper.openPhoneDialer(context, phoneNumber) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MutedBlueSoft,
                contentColor = DeepNavy
            ),
            modifier = modifier.size(44.dp)
        ) {
            Icon(Icons.Default.Phone, contentDescription = "Call $phoneNumber", modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
fun JobProgressStepper(currentStatus: JobStatus) {
    if (currentStatus == JobStatus.CANCELLED) {
        Surface(
            color = SoftRedBg,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Job Cancelled — Normal workflow steps are locked.",
                style = MaterialTheme.typography.labelMedium,
                color = SoftRed,
                modifier = Modifier.padding(12.dp)
            )
        }
        return
    }

    val steps = JobStatus.workflowSteps
    val activeIdx = currentStatus.stepIndex

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, step ->
            val isCompleted = idx < activeIdx
            val isCurrent = idx == activeIdx
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(86.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (idx == 0) Color.Transparent else if (idx <= activeIdx) DeepNavy else BorderHairline)
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCompleted -> SoftGreen
                                    isCurrent -> DeepNavy
                                    else -> BorderHairline
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCompleted) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        } else {
                            Text(
                                text = "${idx + 1}",
                                color = if (isCurrent) PureWhite else SlateSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (idx == steps.lastIndex) Color.Transparent else if (idx < activeIdx) DeepNavy else BorderHairline)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = step.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) DeepNavy else if (isCompleted) SoftGreen else SlateMuted,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    lineHeight = 13.sp
                )
            }
        }
    }
}

@Composable
fun WorkshopPhotoImage(
    uri: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val drawableId = remember(uri) { MediaHelper.resolveDrawableResId(uri) }
    if (drawableId != null) {
        Image(
            painter = painterResource(id = drawableId),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        AsyncImage(
            model = uri,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

@Composable
fun FullScreenPhotoDialog(
    photo: JobPhoto,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            WorkshopPhotoImage(
                uri = photo.uri,
                contentDescription = photo.caption,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 72.dp, horizontal = 12.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = photo.category.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite
                    )
                    Text(
                        text = "Uploaded by ${photo.uploadedBy} • ${WorkshopCalculations.formatDateTime(photo.uploadedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.78f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = PureWhite)
                }
            }
            if (photo.caption.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(20.dp)
                ) {
                    Text(
                        text = photo.caption,
                        color = PureWhite,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PdfPreviewDialog(
    pdfFile: File,
    title: String,
    onDismiss: () -> Unit,
    onDownloaded: (String) -> Unit
) {
    val context = LocalContext.current
    var bitmaps by remember(pdfFile) { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(pdfFile) {
        bitmaps = PdfDocumentGenerator.renderPdfPreviewBitmaps(pdfFile)
    }

    DisposableEffect(pdfFile) {
        onDispose {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CanvasBackground,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                IosTopBar(
                    title = title,
                    subtitle = pdfFile.name,
                    onBack = onDismiss,
                    actions = {
                        IconButton(
                            onClick = {
                                val savedPath = PdfDocumentGenerator.saveToDownloads(context, pdfFile)
                                onDownloaded("Saved PDF to $savedPath")
                            },
                            modifier = Modifier.testTag("pdf_download_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = DeepNavy)
                        }
                        IconButton(
                            onClick = { PdfDocumentGenerator.sharePdf(context, pdfFile, title) },
                            modifier = Modifier.testTag("pdf_share_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = DeepNavy)
                        }
                    }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (bitmaps.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = DeepNavy)
                        }
                    } else {
                        bitmaps.forEachIndexed { idx, bmp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = 3.dp,
                                border = BorderStroke(1.dp, BorderHairline),
                                color = PureWhite,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "$title page ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                Surface(
                    color = PureWhite,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { PdfDocumentGenerator.sharePdf(context, pdfFile, title) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share PDF")
                        }
                        Button(
                            onClick = {
                                val savedPath = PdfDocumentGenerator.saveToDownloads(context, pdfFile)
                                onDownloaded("PDF downloaded to $savedPath")
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download PDF")
                        }
                    }
                }
            }
        }
    }
}

data class BarChartEntry(
    val label: String,
    val value: Double,
    val highlight: Boolean = false
)

@Composable
fun CleanBarChart(
    entries: List<BarChartEntry>,
    height: Dp = 150.dp,
    barColor: Color = MutedSteelBlue,
    highlightColor: Color = DeepNavy
) {
    val maxVal = (entries.maxOfOrNull { it.value } ?: 1.0).coerceAtLeast(1.0)
    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(top = 8.dp, bottom = 4.dp)
        ) {
            val count = entries.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.48f).coerceIn(14f, 44f)

            // Subtle horizontal guide lines
            for (i in 0..3) {
                val y = size.height * i / 3f
                drawLine(
                    color = DividerLight,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            entries.forEachIndexed { idx, item ->
                if (item.value > 0.0) {
                    val ratio = (item.value / maxVal).toFloat().coerceIn(0.04f, 1f)
                    val barHeight = size.height * ratio
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight
                    drawRoundRect(
                        color = if (item.highlight) highlightColor else barColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            entries.forEach { entry ->
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.highlight) DeepNavy else SlateSecondary,
                    fontWeight = if (entry.highlight) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}
