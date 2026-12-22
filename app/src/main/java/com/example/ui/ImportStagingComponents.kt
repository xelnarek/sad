package com.example.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.data.StagedItem
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.AwbMonoStyle
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ButtonPrimaryBg
import com.example.ui.theme.ButtonPrimaryText
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SegmentAmber
import com.example.ui.theme.SegmentCyan
import com.example.ui.theme.SegmentEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AppViewModel
import java.io.File

fun createTempImageUri(context: android.content.Context): Uri {
    val file = File(context.cacheDir, "camera_images").apply { mkdirs() }
    val image = File(file, "scan_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
}

fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return try {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        rotated
    } catch (_: OutOfMemoryError) {
        bitmap
    }
}

fun decodeSampledBitmapFromUri(context: android.content.Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
    return try {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val height = options.outHeight
        val width = options.outWidth
        val isTallManifest = width > 0 && height > 0 &&
            (maxOf(height, width).toFloat() / minOf(height, width).toFloat()) > 2.2f
        val effectiveMaxDim = if (isTallManifest) maxOf(maxDim, 3200) else maxDim
        var inSampleSize = 1
        if (height > effectiveMaxDim || width > effectiveMaxDim) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= effectiveMaxDim || (halfWidth / inSampleSize) >= effectiveMaxDim) {
                inSampleSize *= 2
            }
        }
        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = maxOf(1, inSampleSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        applyExifOrientation(decoded, orientation)
    } catch (e: Exception) {
        android.util.Log.w("ImportTab", "Failed to decode image bitmap", e)
        null
    }
}

@Composable
internal fun StagingSectionSeparator(
    title: String,
    count: Int,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .uhdGlassSurface(
                shape = RoundedCornerShape(10.dp),
                accentColor = accent
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .background(accent, RoundedCornerShape(2.dp))
        )
        Text(
            text = "$title ($count)",
            fontFamily = SpaceGroteskFontFamily,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = accent.copy(alpha = 0.35f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StagingItemCard(
    item: StagedItem,
    onCopyAwb: () -> Unit,
    onEdit: () -> Unit,
    onToggleStatus: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNeedsConfirm = item.flowStatus == "WYMAGA POTWIERDZENIA" || item.status == "review"
    val isPending = item.flowStatus == "OCZEKIWANIE"
    val isSector = item.type == "sector"
    val statusBadgeColor = when {
        isNeedsConfirm -> MicroStatusWarning
        isSector -> SegmentCyan
        isPending -> SegmentAmber
        else -> SegmentEmerald
    }
    val isDhl = item.awb.length == 10 && item.awb.all { it.isDigit() }
    val isFedex = item.awb.length == 12 && item.awb.all { it.isDigit() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .uhdGlassSurface(
                shape = RoundedCornerShape(14.dp),
                accentColor = if (isNeedsConfirm) MicroStatusWarning else statusBadgeColor.copy(alpha = 0.6f)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .background(SurfaceDarkElevated, RoundedCornerShape(6.dp))
                            .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = when {
                                isSector -> "SEKTOR"
                                isDhl -> "DHL · 10"
                                isFedex -> "FEDEX · 12"
                                else -> "INNE"
                            },
                            color = ChromePlatinum,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Text(
                        text = item.awb,
                        style = AwbMonoStyle.copy(
                            color = TextPrimary,
                            fontSize = 14.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bufor_edit_item_btn_${item.awb}")
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edytuj pozycję",
                            tint = if (isNeedsConfirm) MicroStatusWarning else ChromePlatinum,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onCopyAwb,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Kopiuj AWB", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (isNeedsConfirm && item.issues.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceInput, RoundedCornerShape(8.dp))
                        .border(1.dp, MicroStatusWarning.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Warning, contentDescription = null, tint = MicroStatusWarning, modifier = Modifier.size(14.dp))
                    Text(
                        text = item.issues.joinToString(" • "),
                        color = MicroStatusWarning,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 13.sp
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isSector) {
                    val colliText = "${item.colli?.let { maxOf(1, it) } ?: 1} szt."
                    val weightText = item.weight?.takeIf { it > 0.0 }?.let { "$it kg" } ?: "—"
                    Box(
                        modifier = Modifier
                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                            Text(colliText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Outlined.Scale, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                            Text(weightText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .background(SurfaceDarkElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text("SEKTOR: ${item.dest}", color = ChromePlatinum, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSector) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceDarkElevated)
                            .border(1.dp, if (isNeedsConfirm) MicroStatusWarning else statusBadgeColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleStatus)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                when {
                                    isNeedsConfirm -> Icons.Outlined.Warning
                                    isPending -> Icons.Outlined.Schedule
                                    else -> Icons.Outlined.Inventory2
                                },
                                contentDescription = null,
                                tint = statusBadgeColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = when {
                                    isNeedsConfirm -> "DO POTW."
                                    isPending -> "OCZEKIWANIE"
                                    else -> "ZOSTAJE"
                                },
                                color = statusBadgeColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = statusBadgeColor, modifier = Modifier.size(12.dp))
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("ZATWIERDŹ", color = ButtonPrimaryText, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onReject,
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                    border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Odrzuć", tint = MicroStatusError, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StagingItemEditDialog(
    item: StagedItem,
    onDismiss: () -> Unit,
    onSave: (awb: String, colli: Int?, weight: Double?, dest: String, flowStatus: String, acceptAfter: Boolean) -> Unit
) {
    val isSector = item.type == "sector"
    var awbText by remember(item.id) { mutableStateOf(item.awb) }
    var colliText by remember(item.id) { mutableStateOf((item.colli?.let { maxOf(1, it) } ?: 1).toString()) }
    var weightText by remember(item.id) { mutableStateOf(item.weight?.takeIf { it > 0.0 }?.toString().orEmpty()) }
    var destText by remember(item.id) { mutableStateOf(item.dest.ifBlank { "BRAK" }) }
    var selectedStatus by remember(item.id) {
        mutableStateOf(if (item.flowStatus == "ZOSTAJE") "ZOSTAJE" else "OCZEKIWANIE")
    }
    val cleanedAwb = com.example.data.AwbValidator.cleanAwb(awbText)
    val validation = remember(cleanedAwb) { com.example.data.AwbValidator.validateAwbCarrier(cleanedAwb) }
    val quickSectors = remember { listOf("BRAK", "PATON", "B25", "B10", "WC") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(18.dp))
                Text(
                    text = if (isSector) "Edytuj sektor" else "Szybka edycja w BUFOR",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = awbText,
                    onValueChange = { awbText = it },
                    label = { Text("Numer AWB / HAWB") },
                    singleLine = true,
                    supportingText = {
                        Text(
                            text = if (validation.valid) "Poprawny: ${validation.carrier ?: "AWB"}" else "Nierozpoznany format DHL/FedEx",
                            color = if (validation.valid) SegmentEmerald else MicroStatusWarning,
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bufor_edit_awb_input")
                )

                if (!isSector) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val next = ((colliText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1)
                                colliText = next.toString()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("bufor_edit_colli_minus")
                        ) {
                            Text("−", color = ChromePlatinum, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(
                            value = colliText,
                            onValueChange = { value -> colliText = value.filter { it.isDigit() }.take(4) },
                            label = { Text("Paczki") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bufor_edit_colli_input")
                        )
                        Button(
                            onClick = {
                                val next = ((colliText.toIntOrNull() ?: 1) + 1).coerceAtMost(9999)
                                colliText = next.toString()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("bufor_edit_colli_plus")
                        ) {
                            Text("+", color = ChromePlatinum, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { value -> weightText = value.filter { it.isDigit() || it == '.' || it == ',' }.take(10) },
                        label = { Text("Waga [kg] (kropka lub przecinek)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bufor_edit_weight_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE" to SegmentAmber, "ZOSTAJE" to SegmentEmerald).forEach { (st, accent) ->
                            val selected = selectedStatus == st
                            Surface(
                                onClick = { selectedStatus = st },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.2f) else SurfaceInput,
                                border = BorderStroke(1.dp, if (selected) accent else BorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("bufor_edit_status_${st.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = st,
                                        color = if (selected) accent else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = destText,
                    onValueChange = { destText = it.uppercase() },
                    label = { Text("Sektor") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bufor_edit_sector_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSectors.forEach { sec ->
                        val active = destText.trim().equals(sec, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = { destText = sec },
                            label = { Text(sec, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            val parseInputs = {
                val parsedColli = if (isSector) null else maxOf(1, colliText.toIntOrNull() ?: 1)
                val parsedWeight = if (isSector) null else weightText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                Triple(cleanedAwb, parsedColli, parsedWeight)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val (cAwb, pColli, pWeight) = parseInputs()
                        onSave(cAwb, pColli, pWeight, destText, selectedStatus, false)
                    },
                    border = BorderStroke(1.dp, ChromeSilver),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bufor_edit_save_btn")
                ) {
                    Text("ZAPISZ", color = ChromePlatinum, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val (cAwb, pColli, pWeight) = parseInputs()
                        onSave(cAwb, pColli, pWeight, destText, selectedStatus, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bufor_edit_save_accept_btn")
                ) {
                    Text("DO BAZY", color = ButtonPrimaryText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    )
}

@Composable
fun ImapConfigDialog(
    viewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    val currentHost by viewModel.imapHost.collectAsStateWithLifecycle()
    val currentPort by viewModel.imapPort.collectAsStateWithLifecycle()
    val currentUser by viewModel.imapUser.collectAsStateWithLifecycle()
    val currentPass by viewModel.imapPassword.collectAsStateWithLifecycle()
    val currentFilter by viewModel.imapSubjectFilter.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingImap.collectAsStateWithLifecycle()
    val testResult by viewModel.imapTestResult.collectAsStateWithLifecycle()

    var host by remember { mutableStateOf(currentHost) }
    var portText by remember { mutableStateOf(currentPort.toString()) }
    var user by remember { mutableStateOf(currentUser) }
    var pass by remember { mutableStateOf(currentPass) }
    var filter by remember { mutableStateOf(currentFilter) }
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(currentHost, currentPort, currentUser, currentPass, currentFilter) {
        host = currentHost
        portText = currentPort.toString()
        user = currentUser
        pass = currentPass
        filter = currentFilter
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(18.dp))
                Text(
                    "Konfiguracja Poczty IMAP",
                    fontFamily = SpaceGroteskFontFamily,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Aplikacja łączy się bezpośrednio ze skrzynką pocztową przez protokół IMAP SSL, pobiera maile z awizacją i automatycznie dodaje paczki do bazy.",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    lineHeight = 14.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            host = "imap.gmail.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Gmail (993)", fontSize = 9.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "outlook.office365.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Outlook (993)", fontSize = 9.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "poczta.onet.pl"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Onet / WP", fontSize = 9.sp, color = TextPrimary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Serwer IMAP (Host)", fontSize = 10.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { input ->
                            portText = input.filter { it.isDigit() }.take(5)
                        },
                        label = { Text("Port", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Adres E-mail / Login", fontSize = 10.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SteelAccent,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Hasło / Hasło Aplikacji Google", fontSize = 10.sp) },
                    singleLine = true,
                    visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Pokaż hasło",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SteelAccent,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Filtr (np. DTA numery paczek)", fontSize = 10.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SteelAccent,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Aplikacja automatycznie przeszukuje Temat, Treść oraz Nazwy Załączników. Fraza 'DTA numery paczek' zawęzi import do właściwych wiadomości.",
                    fontSize = 10.sp,
                    color = TextSecondary,
                    lineHeight = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceInput, RoundedCornerShape(8.dp))
                        .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(16.dp))
                    Text(
                        "Wskazówka Gmail: Włącz weryfikację 2-etapową na koncie Google, wejdź w 'Hasła do aplikacji' i wygeneruj 16-znakowe hasło dla tej aplikacji.",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        lineHeight = 13.sp
                    )
                }

                val resultText = testResult
                if (!resultText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(8.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(resultText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }

                Button(
                    onClick = {
                        val p = portText.toIntOrNull() ?: 993
                        viewModel.saveImapConfig(host, p, user, pass, filter)
                        viewModel.testImapConnection()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                    border = BorderStroke(1.dp, BorderLight),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ChromePlatinum)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sprawdzanie...", fontSize = 10.sp, color = ChromePlatinum)
                    } else {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("TESTUJ POŁĄCZENIE ZE SKRZYNKĄ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChromePlatinum)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = portText.toIntOrNull() ?: 993
                    viewModel.saveImapConfig(host, p, user, pass, filter)
                    viewModel.showImapConfigDialog.value = false
                    viewModel.syncFromInbox(directToDb = true)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ZAPISZ I POBIERZ", fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = ButtonPrimaryText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    val p = portText.toIntOrNull() ?: 993
                    viewModel.saveImapConfig(host, p, user, pass, filter)
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ZAPISZ", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp)
    )
}
