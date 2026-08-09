/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.statusbar.bubblenotice

import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.android.systemui.res.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

data class BubbleNoticeCallbacks(
    val onBubbleTap: (String) -> Unit,
    val onDismiss: (String) -> Unit,
    val onOpen: (String) -> Unit,
    val onReply: (String) -> Unit,
    val onSendReply: (String, String) -> Unit,
    val onCancelReply: () -> Unit,
    val onAction: (String, Int) -> Unit,
    val onCollapse: () -> Unit,
    val onDragBy: (Float, Float) -> Unit,
    val onBoundsChanged: (Rect?) -> Unit,
)

@Composable
fun BubbleNoticeCompose(
    stateHolder: State<BubbleNoticeUiState>,
    callbacks: BubbleNoticeCallbacks,
) {
    val state = stateHolder.value
    if (!state.visible || state.bubbles.isEmpty()) {
        callbacks.onBoundsChanged(null)
        return
    }
    var touchBounds by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 120.dp, bottom = 120.dp)
                    .offset {
                        IntOffset(state.offsetXPx.roundToInt(), state.offsetYPx.roundToInt())
                    }
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            callbacks.onDragBy(dragAmount.x, dragAmount.y)
                        }
                    }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        val rect =
                            Rect(
                                b.left.toInt(),
                                b.top.toInt(),
                                b.right.toInt(),
                                b.bottom.toInt(),
                            )
                        if (rect != touchBounds) {
                            touchBounds = rect
                            callbacks.onBoundsChanged(rect)
                        }
                    },
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            state.bubbles.take(5).forEach { item ->
                BubbleCard(
                    item = item,
                    expanded = state.expandedKey == item.key,
                    composingReply = state.composingReplyKey == item.key,
                    callbacks = callbacks,
                )
            }
        }
    }
}

@Composable
private fun BubbleCard(
    item: BubbleNoticeItem,
    expanded: Boolean,
    composingReply: Boolean,
    callbacks: BubbleNoticeCallbacks,
) {
    val width by animateDpAsState(
        targetValue = if (expanded) 300.dp else 56.dp,
        label = "bubbleWidth",
    )
    val radius by animateDpAsState(
        targetValue = if (expanded) 20.dp else 28.dp,
        label = "bubbleRadius",
    )
    val cardModifier =
        Modifier
            .width(width)
            .then(
                if (expanded) {
                    Modifier.wrapContentHeight().heightIn(min = 140.dp, max = 480.dp)
                } else {
                    Modifier.height(56.dp)
                },
            )
            .background(Color(0xE6121212), RoundedCornerShape(radius))
            .semantics {
                contentDescription = item.appLabel.ifBlank { item.title }
            }
            .then(
                if (expanded) {
                    Modifier
                } else {
                    Modifier.clickable { callbacks.onBubbleTap(item.key) }
                },
            )
            .padding(if (expanded) 12.dp else 0.dp)

    Box(modifier = cardModifier) {
        if (!expanded) {
            CompactBubble(item)
        } else {
            ExpandedBubble(
                item = item,
                composingReply = composingReply,
                callbacks = callbacks,
            )
        }
    }
}

@Composable
private fun CompactBubble(item: BubbleNoticeItem) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BubbleIcon(item.icon, sizeDp = 40)
        if (item.count > 1) {
            Text(
                text = stringResource(R.string.bubble_notice_count_more, item.count - 1),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-4).dp, y = 4.dp)
                        .background(Color(0xFFB3261E), CircleShape)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedBubble(
    item: BubbleNoticeItem,
    composingReply: Boolean,
    callbacks: BubbleNoticeCallbacks,
) {
    var replyText by remember(item.key, composingReply) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(composingReply) {
        if (composingReply) {
            // Wait for the overlay window to become focusable, then focus the field.
            delay(80)
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (composingReply) {
                            callbacks.onCancelReply()
                        } else {
                            callbacks.onCollapse()
                        }
                    },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BubbleIcon(item.icon, sizeDp = 36)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.text,
                    color = Color(0xFFCFCFCF),
                    fontSize = 12.sp,
                    maxLines = if (composingReply) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (composingReply) {
            BasicTextField(
                value = replyText,
                onValueChange = { replyText = it },
                singleLine = false,
                maxLines = 4,
                cursorBrush = SolidColor(Color(0xFFA8C7FA)),
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onSend = {
                            val trimmed = replyText.trim()
                            if (trimmed.isNotEmpty()) {
                                callbacks.onSendReply(item.key, trimmed)
                            }
                        },
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .background(Color(0xFF2B2B2B), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box {
                        if (replyText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bubble_notice_reply_hint),
                                color = Color(0xFF9E9E9E),
                                fontSize = 14.sp,
                            )
                        }
                        inner()
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { callbacks.onCancelReply() }) {
                    Text(
                        stringResource(R.string.bubble_notice_cancel_reply),
                        color = Color(0xFFCFCFCF),
                    )
                }
                TextButton(
                    onClick = {
                        val trimmed = replyText.trim()
                        if (trimmed.isNotEmpty()) {
                            callbacks.onSendReply(item.key, trimmed)
                        }
                    },
                ) {
                    Text(stringResource(R.string.bubble_notice_send), color = Color(0xFFA8C7FA))
                }
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                TextButton(onClick = { callbacks.onDismiss(item.key) }) {
                    Text(stringResource(R.string.bubble_notice_dismiss), color = Color(0xFFFFB4AB))
                }
                if (item.canInlineReply || item.replyActionIndex != null) {
                    TextButton(onClick = { callbacks.onReply(item.key) }) {
                        Text(stringResource(R.string.bubble_notice_reply), color = Color(0xFFA8C7FA))
                    }
                }
                TextButton(onClick = { callbacks.onOpen(item.key) }) {
                    Text(stringResource(R.string.bubble_notice_open), color = Color(0xFFA8C7FA))
                }
                item.actions.forEachIndexed { index, action ->
                    if (index == item.replyActionIndex || action.isReply) {
                        return@forEachIndexed
                    }
                    TextButton(onClick = { callbacks.onAction(item.key, index) }) {
                        Text(
                            text = action.label,
                            color = Color(0xFFE6E1E5),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 140.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleIcon(icon: Drawable?, sizeDp: Int) {
    val bitmap =
        remember(icon) {
            try {
                icon?.toBitmap(sizeDp * 3, sizeDp * 3)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    Box(
        modifier =
            Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(Color(0xFF2B2B2B)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(sizeDp.dp).clip(CircleShape),
            )
        }
    }
}
