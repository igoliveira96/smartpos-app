package com.igorgoulart.smartpos.ui

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.igorgoulart.smartpos.core.ui.R

@Composable
fun SmartPosLogo(size: Dp, shape: Shape = RoundedCornerShape(percent = 22)) {
    Surface(
        modifier = Modifier.size(size).testTag("smartpos-logo"),
        shape = shape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            // The launcher displays the central 72 dp of the 108 dp adaptive icon layer.
            modifier = Modifier.requiredSize(size * (108f / 72f))
        )
    }
}
