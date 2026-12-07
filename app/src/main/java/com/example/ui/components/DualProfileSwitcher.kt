package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.ProfileMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

/**
 * Compact segmented Dual-Profile Switcher placed in the top app bar.
 * Lets users toggle seamlessly between Personal (Social) and Business modes,
 * immediately updating the feed filter and navigation context.
 */
@Composable
fun DualProfileSwitcherHeader(
    activeMode: ProfileMode,
    onSwitchMode: (ProfileMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusiness = activeMode.isBusinessOrInvestor
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBusiness) AmberGold.copy(alpha = 0.55f) else IndigoAccent.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("dual_profile_switcher")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(3.dp)
        ) {
            val segmentWidth = maxWidth / 2
            val sliderOffset by animateDpAsState(
                targetValue = if (isBusiness) segmentWidth else 0.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "dual_profile_slider"
            )
            val sliderColor by animateColorAsState(
                targetValue = if (isBusiness) AmberGold else IndigoAccent,
                animationSpec = tween(220),
                label = "dual_profile_slider_color"
            )

            Box(
                modifier = Modifier
                    .offset(x = sliderOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(15.dp))
                    .background(sliderColor)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Personal Mode Segment
                val personalTextColor by animateColorAsState(
                    targetValue = if (!isBusiness) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    animationSpec = tween(180),
                    label = "personal_text_color"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "الوضع الشخصي Personal Mode"
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (isBusiness) onSwitchMode(ProfileMode.SOCIAL)
                        }
                        .testTag("switcher_personal_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (!isBusiness) Icons.Default.Person else Icons.Outlined.Person,
                            contentDescription = null,
                            tint = personalTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "شخصي • Personal",
                            fontSize = 12.sp,
                            fontWeight = if (!isBusiness) FontWeight.Black else FontWeight.SemiBold,
                            color = personalTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Business Mode Segment
                val businessTextColor by animateColorAsState(
                    targetValue = if (isBusiness) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    animationSpec = tween(180),
                    label = "business_text_color"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "وضع الأعمال Business Mode"
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!isBusiness) onSwitchMode(ProfileMode.BUSINESS)
                        }
                        .testTag("switcher_business_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isBusiness) Icons.Default.BusinessCenter else Icons.Outlined.BusinessCenter,
                            contentDescription = null,
                            tint = businessTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "أعمال • Business",
                            fontSize = 12.sp,
                            fontWeight = if (isBusiness) FontWeight.Black else FontWeight.SemiBold,
                            color = businessTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Rich Dual-Profile Switcher card for the Profile screen, showing the active context
 * (Personal social identity vs Business/Enterprise identity).
 */
@Composable
fun DualProfileSwitcherCard(
    user: UserProfileEntity?,
    activeMode: ProfileMode,
    onSwitchMode: (ProfileMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusiness = activeMode.isBusinessOrInvestor
    val accentColor = if (isBusiness) AmberGold else IndigoAccent
    val isVerified = user?.verificationStatus?.contains("VERIFIED") == true

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_dual_switcher_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.18f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isBusiness) Icons.Default.BusinessCenter else Icons.Default.Person,
                                contentDescription = null,
                                tint = if (isBusiness) AmberGold else IndigoAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isBusiness) "الوضع التجاري والأعمال (Business)" else "الوضع الشخصي والاجتماعي (Personal)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isBusiness && isVerified) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "موثق",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isBusiness) {
                                "تظهر في الخلاصة: المشاريع، الخدمات، سوق الجملة وقصص الأعمال"
                            } else {
                                "تظهر في الخلاصة: يوميات الأصدقاء، الريلز والمحتوى الاجتماعي"
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Segmented Pill Slider
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(3.dp)
            ) {
                val segmentWidth = maxWidth / 2
                val offset by animateDpAsState(
                    targetValue = if (isBusiness) segmentWidth else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "card_slider_offset"
                )
                val pillColor by animateColorAsState(
                    targetValue = accentColor,
                    animationSpec = tween(220),
                    label = "card_pill_color"
                )

                Box(
                    modifier = Modifier
                        .offset(x = offset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .shadow(3.dp, RoundedCornerShape(11.dp))
                        .clip(RoundedCornerShape(11.dp))
                        .background(pillColor)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSwitchMode(ProfileMode.SOCIAL) }
                            .testTag("profile_card_personal_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (!isBusiness) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "حساب شخصي",
                                fontSize = 12.sp,
                                fontWeight = if (!isBusiness) FontWeight.Black else FontWeight.Medium,
                                color = if (!isBusiness) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSwitchMode(ProfileMode.BUSINESS) }
                            .testTag("profile_card_business_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BusinessCenter,
                                contentDescription = null,
                                tint = if (isBusiness) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "حساب أعمال",
                                fontSize = 12.sp,
                                fontWeight = if (isBusiness) FontWeight.Black else FontWeight.Medium,
                                color = if (isBusiness) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}
