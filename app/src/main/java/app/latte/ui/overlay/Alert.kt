package app.latte.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.latte.AlertButton
import app.latte.AlertRequest
import app.latte.ui.IosColors
import app.latte.ui.LocalLook
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.frosted
import app.latte.ui.rememberLingering

@Composable
fun AlertOverlay() {
    val vm = LocalVm.current
    val (req, p) = rememberLingering(vm.alert, springIn = false)
    if (req == null) return
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f * p))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        IosAlertCard(
            req = req,
            modifier = Modifier.graphicsLayer {
                alpha = p
                val s = 1.12f - 0.12f * p
                scaleX = s
                scaleY = s
            },
            onButton = { button ->
                vm.alert = null
                button.action()
            },
        )
    }
}

/** A UIAlertController-style card. Two buttons sit side by side; more are stacked. */
@Composable
fun IosAlertCard(req: AlertRequest, modifier: Modifier = Modifier, onButton: (AlertButton) -> Unit) {
    val dark = LocalLook.current.dark
    val separator = IosColors.separator(dark)
    Column(modifier.width(270.dp).frosted(Materials.alert(dark), RoundedCornerShape(14.dp))) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 19.dp, bottom = 18.dp)) {
            Text(
                req.title,
                color = IosColors.label(dark),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (req.message != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    req.message,
                    color = IosColors.label(dark),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (req.buttons.size == 2) {
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(separator))
            Row(Modifier.fillMaxWidth().height(44.dp)) {
                AlertButtonView(req.buttons[0], dark, Modifier.weight(1f), onButton)
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(separator))
                AlertButtonView(req.buttons[1], dark, Modifier.weight(1f), onButton)
            }
        } else {
            req.buttons.forEach { b ->
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(separator))
                AlertButtonView(b, dark, Modifier.fillMaxWidth().height(44.dp), onButton)
            }
        }
    }
}

@Composable
private fun AlertButtonView(b: AlertButton, dark: Boolean, modifier: Modifier, onButton: (AlertButton) -> Unit) {
    Box(modifier.clickable { onButton(b) }, contentAlignment = Alignment.Center) {
        Text(
            b.text,
            color = if (b.style == AlertButton.Style.Destructive) IosColors.red(dark) else IosColors.blue(dark),
            fontSize = 17.sp,
            fontWeight = if (b.style == AlertButton.Style.Bold) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
