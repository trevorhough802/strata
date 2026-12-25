package app.strata.launcher.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune

object ActionIcons {
    val apps = Icons.Rounded.Apps; val search = Icons.Rounded.Search; val torch = Icons.Rounded.FlashlightOn; val lock = Icons.Rounded.Lock
    val tune = Icons.Rounded.Tune; val layers = Icons.Rounded.Layers; val link = Icons.Rounded.Link; val play = Icons.Rounded.PlayArrow
    val contrast = Icons.Rounded.Contrast; val undo = Icons.AutoMirrored.Rounded.Undo; val camera = Icons.Rounded.CameraAlt
    val power = Icons.Rounded.PowerSettingsNew; val timer = Icons.Rounded.Timer; val dash = Icons.Rounded.Dashboard; val bolt = Icons.Rounded.Bolt
}

fun panelIcon(id: String) = when (id) {
    "internet" -> Icons.Rounded.Wifi; "bluetooth" -> Icons.Rounded.Bluetooth; "ringer" -> Icons.AutoMirrored.Rounded.VolumeUp
    "shot" -> Icons.Rounded.Screenshot; "android" -> Icons.Rounded.Settings; else -> actionIcon(app.strata.launcher.Act(id))
}
