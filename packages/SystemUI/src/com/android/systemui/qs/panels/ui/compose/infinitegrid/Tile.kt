/*
 * Copyright (C) 2024 The Android Open Source Project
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

@file:OptIn(ExperimentalFoundationApi::class)

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import android.content.res.Resources
import android.service.quicksettings.Tile.STATE_ACTIVE
import android.service.quicksettings.Tile.STATE_INACTIVE
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchTraced as launch
import com.android.compose.animation.Expandable
import com.android.compose.animation.bounceable
import com.android.compose.modifiers.thenIf
import com.android.systemui.Flags
import com.android.systemui.animation.Expandable
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.haptics.msdl.qs.TileHapticsViewModel
import com.android.systemui.haptics.msdl.qs.TileHapticsViewModelFactoryProvider
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.flags.QsDetailedView
import com.android.systemui.qs.panels.ui.compose.BounceableInfo
import com.android.systemui.qs.panels.ui.compose.IosCircularTileCornerRadius
import com.android.systemui.qs.panels.ui.compose.nothingBentoBluetoothColors
import com.android.systemui.qs.panels.ui.compose.materialLabeledTileColors
import com.android.systemui.qs.panels.ui.compose.rememberMaterialLabeledDesign
import com.android.systemui.qs.panels.ui.compose.usesMaterialLabeledStyle
import com.android.systemui.qs.panels.ui.compose.rememberNothingBentoDesign
import com.android.systemui.qs.panels.ui.compose.rememberNothingOsDesign
import com.android.systemui.qs.panels.ui.compose.rememberQsControlCenterDesign
import com.android.systemui.qs.panels.ui.compose.rememberQsIosStyle
import com.android.systemui.qs.panels.ui.compose.usesCapsuleWideTiles
import com.android.systemui.qs.panels.ui.compose.usesCircularIconTiles
import com.android.systemui.qs.panels.ui.compose.usesNothingBentoStyle
import com.android.systemui.qs.panels.ui.compose.usesStockLabelOnlySmallTiles
import com.android.systemui.qs.panels.ui.compose.usesNothingOsStyle
import com.android.systemui.qs.panels.ui.compose.usesNothingIosConceptStyle
import com.android.systemui.qs.panels.ui.compose.isNothingBentoPillTile
import com.android.systemui.qs.panels.ui.compose.isNothingBentoSquareTile
import com.android.systemui.qs.panels.ui.compose.NothingBentoBluetoothTileContent
import com.android.systemui.qs.panels.ui.compose.NothingBentoPillTileContent
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.InactiveCornerRadius
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.TileHeight
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.longPressLabel
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileUiState
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.tiles.RingerModeTile
import com.android.systemui.qs.tiles.SafeAlertModeTile
import com.android.systemui.qs.tiles.SoundTile
import com.android.systemui.qs.tileimpl.RingerQSTileViewImpl
import com.android.systemui.qs.tileimpl.SafeAlertQSTileViewImpl
import com.android.systemui.qs.panels.ui.viewmodel.toUiState
import com.android.systemui.qs.tileimpl.QSTileImpl
import com.android.systemui.qs.ui.compose.borderOnFocus
import com.android.systemui.res.R
import java.util.function.Supplier
import kotlinx.coroutines.CoroutineScope

private const val TEST_TAG_SMALL = "qs_tile_small"
private const val TEST_TAG_LARGE = "qs_tile_large"

@Composable
fun TileLazyGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        state = state,
        columns = columns,
        verticalArrangement = spacedBy(CommonTileDefaults.TileArrangementPadding),
        horizontalArrangement = spacedBy(CommonTileDefaults.TileArrangementPadding),
        contentPadding = contentPadding,
        modifier = modifier,
        content = content,
    )
}

@Composable
fun Tile(
    tile: TileViewModel,
    iconOnly: Boolean,
    squishiness: () -> Float,
    coroutineScope: CoroutineScope,
    bounceableInfo: BounceableInfo,
    tileHapticsViewModelFactoryProvider: TileHapticsViewModelFactoryProvider,
    modifier: Modifier = Modifier,
    detailsViewModel: DetailsViewModel?,
) {
    when (tile.spec.spec) {
        SafeAlertModeTile.TILE_SPEC ->
            return ZoneQSTileAndroidView(
                tile = tile,
                viewFactory = { SafeAlertQSTileViewImpl(it) },
                squishiness = squishiness,
                modifier = modifier,
            )
        RingerModeTile.TILE_SPEC, SoundTile.TILE_SPEC ->
            return ZoneQSTileAndroidView(
                tile = tile,
                viewFactory = { RingerQSTileViewImpl(it) },
                squishiness = squishiness,
                modifier = modifier,
            )
    }

    val state: QSTile.State by tile.state.collectAsStateWithLifecycle(tile.currentState)
    val currentBounceableInfo by rememberUpdatedState(bounceableInfo)
    val resources = resources()
    val uiState = remember(state, resources) { state.toUiState(resources) }
    val qsIosStyle = rememberQsIosStyle()
    val colors =
        when {
            qsIosStyle.usesMaterialLabeledStyle() ->
                materialLabeledTileColors(uiState.state)
            qsIosStyle.usesNothingBentoStyle() && isNothingBentoSquareTile(tile.spec.spec) ->
                nothingBentoBluetoothColors(uiState.state)
            else -> TileDefaults.getColorForState(tile.spec.spec, uiState, iconOnly)
        }
    val hapticsViewModel: TileHapticsViewModel? =
        rememberViewModel(traceName = "TileHapticsViewModel") {
            tileHapticsViewModelFactoryProvider.getHapticsViewModelFactory()?.create(tile)
        }

    // TODO(b/361789146): Draw the shapes instead of clipping
    val bentoDesign = rememberNothingBentoDesign()
    val materialDesign = rememberMaterialLabeledDesign()
    val tileShape =
        when {
            qsIosStyle.usesMaterialLabeledStyle() -> materialDesign.tileShape
            qsIosStyle.usesNothingBentoStyle() && iconOnly ->
                RoundedCornerShape(bentoDesign.circleTileSize / 2)
            qsIosStyle.usesNothingBentoStyle() && isNothingBentoSquareTile(tile.spec.spec) ->
                bentoDesign.squareShape
            qsIosStyle.usesNothingBentoStyle() && !iconOnly -> bentoDesign.pillShape
            else -> TileDefaults.animateTileShape(uiState.state, iconOnly = iconOnly)
        }
    val focusCornerSize =
        if (iconOnly && qsIosStyle.usesCircularIconTiles()) {
            TileDefaults.circularFocusCornerSize()
        } else {
            tileShape.topEnd
        }
    val animatedColor by animateColorAsState(colors.background, label = "QSTileBackgroundColor")

    TileExpandable(
        color = { animatedColor },
        shape = tileShape,
        squishiness = squishiness,
        hapticsViewModel = hapticsViewModel,
        modifier =
            modifier
                .borderOnFocus(color = MaterialTheme.colorScheme.secondary, focusCornerSize)
                .fillMaxWidth()
                .bounceable(
                    bounceable = currentBounceableInfo.bounceable,
                    previousBounceable = currentBounceableInfo.previousTile,
                    nextBounceable = currentBounceableInfo.nextTile,
                    orientation = Orientation.Horizontal,
                    bounceEnd = currentBounceableInfo.bounceEnd,
                ),
    ) { expandable, interactionSource ->
        val longClick: (() -> Unit)? =
            {
                    hapticsViewModel?.setTileInteractionState(
                        TileHapticsViewModel.TileInteractionState.LONG_CLICKED
                    )
                    tile.onLongClick(expandable)
                }
                .takeIf { uiState.handlesLongClick }
        TileContainer(
            onClick = {
                var hasDetails = false
                if (QsDetailedView.isEnabled) {
                    hasDetails = detailsViewModel?.onTileClicked(tile.spec) == true
                }
                if (!hasDetails) {
                    // For those tile's who doesn't have a detailed view, process with their
                    // `onClick` behavior.
                    tile.onClick(expandable)
                    hapticsViewModel?.setTileInteractionState(
                        TileHapticsViewModel.TileInteractionState.CLICKED
                    )
                    if (uiState.accessibilityUiState.toggleableState != null) {
                        coroutineScope.launch { currentBounceableInfo.bounceable.animateBounce() }
                    }
                }
            },
            onLongClick = longClick,
            uiState = uiState,
            iconOnly = iconOnly,
            interactionSource = interactionSource,
        ) {
            val icon = getTileIcon(icon = uiState.icon)
            when {
                qsIosStyle.usesNothingBentoStyle() && iconOnly ->
                    SmallTileContent(
                        icon = icon,
                        color = colors.icon,
                        modifier = Modifier.align(Alignment.Center),
                    )
                qsIosStyle.usesNothingBentoStyle() &&
                    isNothingBentoSquareTile(tile.spec.spec) ->
                    NothingBentoBluetoothTileContent(
                        uiState = uiState,
                        icon = icon,
                        colors = colors,
                        design = bentoDesign,
                    )
                qsIosStyle.usesNothingBentoStyle() &&
                    !iconOnly &&
                    isNothingBentoPillTile(tile.spec.spec) ->
                    NothingBentoPillTileContent(
                        uiState = uiState,
                        icon = icon,
                        colors = colors,
                        design = bentoDesign,
                    )
                iconOnly && qsIosStyle.usesStockLabelOnlySmallTiles() ->
                    SmallTileLabelOnly(
                        label = uiState.label,
                        color = colors.label,
                        modifier = Modifier.align(Alignment.Center),
                    )
                iconOnly ->
                    SmallTileContent(
                        icon = icon,
                        color = colors.icon,
                        modifier = Modifier.align(Alignment.Center),
                    )
                else -> {
                    val iconShape = TileDefaults.animateIconShape(uiState.state)
                    val secondaryClick: (() -> Unit)? =
                        {
                                hapticsViewModel?.setTileInteractionState(
                                    TileHapticsViewModel.TileInteractionState.CLICKED
                                )
                                tile.onSecondaryClick()
                            }
                            .takeIf { uiState.handlesSecondaryClick }
                    LargeTileContent(
                        label = uiState.label,
                        secondaryLabel = uiState.secondaryLabel,
                        icon = icon,
                        sideDrawable = uiState.sideDrawable,
                        colors = colors,
                        iconShape = iconShape,
                        toggleClick = secondaryClick,
                        onLongClick = longClick,
                        accessibilityUiState = uiState.accessibilityUiState,
                        squishiness = squishiness,
                    )
                }
            }
        }
    }
}

@Composable
private fun TileExpandable(
    color: () -> Color,
    shape: Shape,
    squishiness: () -> Float,
    hapticsViewModel: TileHapticsViewModel?,
    modifier: Modifier = Modifier,
    content: @Composable (Expandable, MutableInteractionSource) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    QsTilePressHapticEffect(interactionSource)
    Expandable(
        color = color(),
        shape = shape,
        modifier =
            modifier
                .clip(shape)
                .verticalSquish(squishiness)
                .qsTilePressScale(interactionSource),
    ) {
        content(hapticsViewModel?.createStateAwareExpandable(it) ?: it, interactionSource)
    }
}

@Composable
fun TileContainer(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    uiState: TileUiState,
    iconOnly: Boolean,
    interactionSource: MutableInteractionSource,
    content: @Composable BoxScope.() -> Unit,
) {
    val qsStyle = rememberQsIosStyle()
    val tileHeight =
        when {
            qsStyle.usesMaterialLabeledStyle() -> rememberMaterialLabeledDesign().tileHeight
            qsStyle.usesNothingBentoStyle() -> rememberNothingBentoDesign().tileHeight
            qsStyle.usesNothingOsStyle() -> rememberNothingOsDesign().tileHeight
            else -> TileHeight
        }
    Box(
        modifier =
            Modifier.height(tileHeight)
                .fillMaxWidth()
                .tileCombinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    uiState = uiState,
                    iconOnly = iconOnly,
                    interactionSource = interactionSource,
                )
                .sysuiResTag(if (iconOnly) TEST_TAG_SMALL else TEST_TAG_LARGE)
                .tilePadding(),
        content = content,
    )
}

@Composable
fun LargeStaticTile(uiState: TileUiState, modifier: Modifier = Modifier) {
    val colors = TileDefaults.getColorForState(uiState = uiState, iconOnly = false)

    Box(
        modifier
            .clip(TileDefaults.animateTileShape(state = uiState.state))
            .background(colors.background)
            .height(TileHeight)
            .tilePadding()
    ) {
        LargeTileContent(
            label = uiState.label,
            secondaryLabel = "",
            icon = getTileIcon(icon = uiState.icon),
            sideDrawable = null,
            colors = colors,
            squishiness = { 1f },
        )
    }
}

@Composable
private fun getTileIcon(icon: Supplier<QSTile.Icon?>): Icon {
    val context = LocalContext.current
    return icon.get()?.let {
        if (it is QSTileImpl.ResourceIcon) {
            Icon.Resource(it.resId, null)
        } else {
            Icon.Loaded(it.getDrawable(context), null)
        }
    } ?: Icon.Resource(R.drawable.ic_error_outline, null)
}

fun tileHorizontalArrangement(): Arrangement.Horizontal {
    return spacedBy(space = CommonTileDefaults.TileArrangementPadding, alignment = Alignment.Start)
}

fun Modifier.tilePadding(): Modifier {
    return padding(CommonTileDefaults.TilePadding)
}

@Composable
fun Modifier.tileCombinedClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    uiState: TileUiState,
    iconOnly: Boolean,
    interactionSource: MutableInteractionSource,
): Modifier {
    val longPressLabel = longPressLabel()
    // Compose Foundation 1.8+: interactionSource requires indication together.
    // null indication — press scale / haptics come from QsTilePressFeedback.
    return combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
            onClickLabel = uiState.accessibilityUiState.clickLabel,
            onLongClickLabel = longPressLabel,
            hapticFeedbackEnabled = false,
        )
        .semantics {
            role = uiState.accessibilityUiState.accessibilityRole
            if (uiState.accessibilityUiState.accessibilityRole == Role.Switch) {
                uiState.accessibilityUiState.toggleableState?.let { toggleableState = it }
            }
            stateDescription = uiState.accessibilityUiState.stateDescription
        }
        .thenIf(iconOnly) {
            Modifier.semantics {
                contentDescription = uiState.accessibilityUiState.contentDescription
            }
        }
}

data class TileColors(
    val background: Color,
    val iconBackground: Color,
    val label: Color,
    val secondaryLabel: Color,
    val icon: Color,
)

private object TileDefaults {
    val ActiveIconCornerRadius = 16.dp
    val ActiveTileCornerRadius = 24.dp

    /** An active tile without dual target uses the active color as background */
    @Composable
    fun activeTileColors(): TileColors =
        TileColors(
            background = MaterialTheme.colorScheme.primary,
            iconBackground = MaterialTheme.colorScheme.primary,
            label = MaterialTheme.colorScheme.onPrimary,
            secondaryLabel = MaterialTheme.colorScheme.onPrimary,
            icon = MaterialTheme.colorScheme.onPrimary,
        )

    /** An active tile with dual target only show the active color on the icon */
    @Composable
    fun activeDualTargetTileColors(): TileColors =
        TileColors(
            background = MaterialTheme.colorScheme.surfaceVariant,
            iconBackground = MaterialTheme.colorScheme.primary,
            label = MaterialTheme.colorScheme.onSurfaceVariant,
            secondaryLabel = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = MaterialTheme.colorScheme.onPrimary,
        )

    @Composable
    fun inactiveDualTargetTileColors(): TileColors =
        TileColors(
            background = MaterialTheme.colorScheme.surfaceVariant,
            iconBackground = MaterialTheme.colorScheme.surfaceContainerHighest,
            label = MaterialTheme.colorScheme.onSurfaceVariant,
            secondaryLabel = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = MaterialTheme.colorScheme.onSurfaceVariant,
        )

    @Composable
    fun inactiveTileColors(): TileColors =
        TileColors(
            background = MaterialTheme.colorScheme.surfaceVariant,
            iconBackground = MaterialTheme.colorScheme.surfaceVariant,
            label = MaterialTheme.colorScheme.onSurfaceVariant,
            secondaryLabel = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = MaterialTheme.colorScheme.onSurfaceVariant,
        )

    @Composable
    fun unavailableTileColors(): TileColors =
        TileColors(
            background = MaterialTheme.colorScheme.surface,
            iconBackground = MaterialTheme.colorScheme.surface,
            label = MaterialTheme.colorScheme.onSurface,
            secondaryLabel = MaterialTheme.colorScheme.onSurface,
            icon = MaterialTheme.colorScheme.onSurface,
        )

    @Composable
    fun getColorForState(spec: String, uiState: TileUiState, iconOnly: Boolean): TileColors {
        val specActiveBackground =
            if (uiState.state == STATE_ACTIVE) {
                SpecAwareTileColors.activeBackgroundForSpec(spec)
            } else {
                null
            }
        if (specActiveBackground != null) {
            val onSpec = SpecAwareTileColors.onActiveContentColor(spec)
            return if (uiState.handlesSecondaryClick && !iconOnly) {
                TileColors(
                    background = MaterialTheme.colorScheme.surfaceVariant,
                    iconBackground = specActiveBackground,
                    label = MaterialTheme.colorScheme.onSurfaceVariant,
                    secondaryLabel = MaterialTheme.colorScheme.onSurfaceVariant,
                    icon = onSpec,
                )
            } else {
                TileColors(
                    background = specActiveBackground,
                    iconBackground = specActiveBackground,
                    label = onSpec,
                    secondaryLabel = onSpec,
                    icon = onSpec,
                )
            }
        }
        return getColorForState(uiState, iconOnly)
    }

    @Composable
    fun getColorForState(uiState: TileUiState, iconOnly: Boolean): TileColors {
        return when (uiState.state) {
            STATE_ACTIVE -> {
                if (uiState.handlesSecondaryClick && !iconOnly) {
                    activeDualTargetTileColors()
                } else {
                    activeTileColors()
                }
            }

            STATE_INACTIVE -> {
                if (uiState.handlesSecondaryClick && !iconOnly) {
                    inactiveDualTargetTileColors()
                } else {
                    inactiveTileColors()
                }
            }

            else -> unavailableTileColors()
        }
    }

    @Composable
    fun animateIconShape(state: Int): RoundedCornerShape {
        return animateShape(
            state = state,
            activeCornerRadius = ActiveIconCornerRadius,
            label = "QSTileCornerRadius",
            iconOnly = false,
        )
    }

    @Composable
    fun animateTileShape(state: Int, iconOnly: Boolean = false): RoundedCornerShape {
        val qsIosStyle = rememberQsIosStyle()
        if (qsIosStyle.usesCapsuleWideTiles() && !iconOnly) {
            return rememberQsControlCenterDesign().capsuleTileShape
        }
        if (qsIosStyle.usesNothingOsStyle() && !iconOnly) {
            return rememberNothingOsDesign().wideTileShape
        }
        if (qsIosStyle.usesNothingIosConceptStyle() && !iconOnly) {
            return rememberNothingOsDesign().wideTileShape
        }
        if (qsIosStyle.usesMaterialLabeledStyle() && !iconOnly) {
            return rememberMaterialLabeledDesign().tileShape
        }
        return animateShape(
            state = state,
            activeCornerRadius = ActiveTileCornerRadius,
            label = "QSTileIconCornerRadius",
            iconOnly = iconOnly,
        )
    }

    /** Full circle focus ring for icon-only tiles in Option 2. */
    @Composable
    fun circularFocusCornerSize(): CornerSize {
        val corner = remember {
            object : CornerSize {
                override fun toPx(shapeSize: Size, density: Density): Float {
                    return minOf(shapeSize.width, shapeSize.height) / 2f
                }
            }
        }
        return corner
    }

    @Composable
    fun animateShape(
        state: Int,
        activeCornerRadius: Dp,
        label: String,
        iconOnly: Boolean = false,
    ): RoundedCornerShape {
        val qsIosStyle = rememberQsIosStyle()
        val nothingDesign = rememberNothingOsDesign()
        val bentoDesign = rememberNothingBentoDesign()
        val circularTilesEnabled = qsIosStyle.usesCircularIconTiles()
        val animatedCornerRadius by
            animateDpAsState(
                targetValue =
                    when {
                        qsIosStyle.usesNothingBentoStyle() && iconOnly ->
                            bentoDesign.circleTileSize / 2
                        qsIosStyle.usesNothingOsStyle() && iconOnly ->
                            nothingDesign.tileHeight / 2
                        circularTilesEnabled && iconOnly -> CommonTileDefaults.TileHeight / 2
                        circularTilesEnabled -> IosCircularTileCornerRadius
                        state == STATE_ACTIVE -> activeCornerRadius
                        else -> InactiveCornerRadius
                    },
                label = label,
            )

        val corner = remember {
            object : CornerSize {
                override fun toPx(shapeSize: Size, density: Density): Float {
                    return with(density) { animatedCornerRadius.toPx() }
                }
            }
        }
        return RoundedCornerShape(corner)
    }
}

/**
 * A composable function that returns the [Resources]. It will be recomposed when [Configuration]
 * gets updated.
 */
@Composable
@ReadOnlyComposable
private fun resources(): Resources {
    LocalConfiguration.current
    return LocalContext.current.resources
}
