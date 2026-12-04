package com.shivonex.sso.sdk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.GlassBorderHairline
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.GlassTextPrimary
import com.example.ui.theme.NexusCobalt

enum class ShivonexButtonStyle {
    LIGHT_OUTLINED,
    ROYAL_BLUE_FILLED
}

/**
 * Official "Continue with NEXUS" SSO Button for Android Jetpack Compose.
 *
 * Implements Google and Apple SSO design standards:
 * - Minimum 48dp touch target
 * - Official NEXUS brand logo
 * - Clean high-contrast typography
 */
@Composable
fun ContinueWithShivonexButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    style: ShivonexButtonStyle = ShivonexButtonStyle.LIGHT_OUTLINED,
    customText: String = "Continue with NEXUS"
) {
    val shape = RoundedCornerShape(24.dp)

    if (style == ShivonexButtonStyle.LIGHT_OUTLINED) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !isLoading,
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = GlassSurfaceElevated,
                contentColor = GlassTextPrimary
            ),
            border = BorderStroke(1.dp, GlassBorderHairline),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("continue_with_nexus_button")
        ) {
            ButtonContent(isLoading = isLoading, text = customText, textColor = GlassTextPrimary)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled && !isLoading,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = NexusCobalt,
                contentColor = Color.White
            ),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("continue_with_nexus_button")
        ) {
            ButtonContent(isLoading = isLoading, text = customText, textColor = Color.White)
        }
    }
}

@Composable
private fun ButtonContent(
    isLoading: Boolean,
    text: String,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = textColor
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Connecting to NEXUS...",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.nexus_logo),
                contentDescription = "NEXUS Official Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                letterSpacing = 0.2.sp
            )
        }
    }
}
