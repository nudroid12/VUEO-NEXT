package com.vueo.mobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vueo.shared.core.storage.VueoProfile

@Composable
internal fun MobileBottomBar(
    selected: AppTab,
    profile: VueoProfile,
    onSelect: (AppTab) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = 6.dp,
                    bottom = 10.dp,
                ),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(76.dp),
            shape =
                RoundedCornerShape(
                    34.dp
                ),
            color =
                VueoPalette.Nav
                    .copy(
                        alpha = .97f
                    ),
            border =
                androidx.compose
                    .foundation
                    .BorderStroke(
                        width = 1.dp,
                        color =
                            VueoPalette.Stroke
                                .copy(
                                    alpha = .55f
                                ),
                    ),
            shadowElevation =
                14.dp,
        ) {
            Row(
                modifier =
                    Modifier.fillMaxSize(),
                verticalAlignment =
                    Alignment.CenterVertically,
            ) {
                BottomTab(
                    tab = AppTab.HOME,
                    selected = selected,
                    icon =
                        Icons.Default.Home,
                    label = "Home",
                    onSelect = onSelect,
                )

                BottomTab(
                    tab = AppTab.SEARCH,
                    selected = selected,
                    icon =
                        Icons.Default.Search,
                    label = "Search",
                    onSelect = onSelect,
                )

                BottomTab(
                    tab = AppTab.LIBRARY,
                    selected = selected,
                    icon =
                        Icons.Default
                            .VideoLibrary,
                    label = "Library",
                    onSelect = onSelect,
                )

                ProfileBottomTab(
                    tab = AppTab.SETTINGS,
                    selected = selected,
                    profile = profile,
                    onSelect = onSelect,
                )
            }
        }
    }
}

@Composable
private fun RowScope.BottomTab(
    tab: AppTab,
    selected: AppTab,
    icon: ImageVector,
    label: String,
    onSelect: (AppTab) -> Unit,
) {
    NavigationBarItem(
        selected = selected == tab,
        onClick = {
            onSelect(tab)
        },
        icon = {
            Icon(
                imageVector = icon,
                contentDescription =
                    label,
                modifier =
                    Modifier.size(
                        24.dp
                    ),
            )
        },
        label = {
            Text(
                label,
                fontSize = 10.sp,
                fontWeight =
                    if (
                        selected == tab
                    ) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
            )
        },
        colors =
            NavigationBarItemDefaults
                .colors(
                    selectedIconColor =
                        VueoPalette.Accent,
                    selectedTextColor =
                        VueoPalette.Accent,
                    indicatorColor =
                        VueoPalette.Accent
                            .copy(
                                alpha = .16f
                            ),
                    unselectedIconColor =
                        VueoPalette.Muted,
                    unselectedTextColor =
                        VueoPalette.Muted,
                ),
    )
}

@Composable
private fun RowScope.ProfileBottomTab(
    tab: AppTab,
    selected: AppTab,
    profile: VueoProfile,
    onSelect: (AppTab) -> Unit,
) {
    val profileTabSelected = selected == tab
    val profileAvatarSize by animateDpAsState(
        targetValue = if (profileTabSelected) 30.dp else 28.dp,
        animationSpec = tween(
            durationMillis = VueoMotion.QUICK_MS,
            easing = VueoMotion.EaseOut,
        ),
        label = "VUEO profile tab avatar size",
    )
    val profileBorderWidth by animateDpAsState(
        targetValue = if (profileTabSelected) 2.dp else 1.dp,
        animationSpec = tween(
            durationMillis = VueoMotion.QUICK_MS,
            easing = VueoMotion.EaseOut,
        ),
        label = "VUEO profile tab border width",
    )
    val profileBorderColor by animateColorAsState(
        targetValue =
            if (profileTabSelected) {
                VueoPalette.Accent
            } else {
                VueoPalette.Stroke
            },
        animationSpec = tween(
            durationMillis = VueoMotion.QUICK_MS,
            easing = VueoMotion.EaseOut,
        ),
        label = "VUEO profile tab border color",
    )

    NavigationBarItem(
        selected = selected == tab,
        onClick = {
            onSelect(tab)
        },
        icon = {
            Surface(
                modifier =
                    Modifier.size(
                        profileAvatarSize
                    ),
                shape = CircleShape,
                color =
                    VueoPalette.SurfaceStrong,
                border =
                    androidx.compose
                        .foundation
                        .BorderStroke(
                            width =
                                profileBorderWidth,
                            color =
                                profileBorderColor,
                        ),
            ) {
                ProfileAvatar(profile = profile, size = 30)
            }
        },
        label = {
            Text(
                text =
                    profile.name
                        .trim()
                        .ifBlank { "Profile" },
                fontSize = 11.sp,
                fontWeight =
                    if (
                        selected == tab
                    ) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors =
            NavigationBarItemDefaults
                .colors(
                    selectedIconColor =
                        VueoPalette.Accent,
                    selectedTextColor =
                        VueoPalette.Accent,
                    indicatorColor =
                        VueoPalette.Accent
                            .copy(
                                alpha = .12f
                            ),
                    unselectedIconColor =
                        VueoPalette.Muted,
                    unselectedTextColor =
                        VueoPalette.Muted,
                ),
    )
}
