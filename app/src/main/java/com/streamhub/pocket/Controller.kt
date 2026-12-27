package com.streamhub.pocket

import androidx.compose.runtime.*

/** The visible screen registers here for shoulder and trigger buttons. */
object Controller {
    var handler: ((Int) -> Boolean)? = null
}

@Composable
fun OnControllerButton(onButton: (Int) -> Boolean) {
    val latest by rememberUpdatedState(onButton)
    DisposableEffect(Unit) {
        Controller.handler = { latest(it) }
        onDispose { Controller.handler = null }
    }
}
