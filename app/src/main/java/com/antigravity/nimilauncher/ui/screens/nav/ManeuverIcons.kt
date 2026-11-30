package com.antigravity.nimilauncher.ui.screens.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.ForkLeft
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.RampLeft
import androidx.compose.material.icons.rounded.RampRight
import androidx.compose.material.icons.rounded.RoundaboutLeft
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.UTurnRight
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver

/** Maps a Navigation SDK [Maneuver] constant to the closest Material arrow. */
fun maneuverIcon(maneuver: Int): ImageVector = when (maneuver) {
    Maneuver.TURN_LEFT, Maneuver.TURN_KEEP_LEFT -> Icons.Rounded.TurnLeft
    Maneuver.TURN_RIGHT, Maneuver.TURN_KEEP_RIGHT -> Icons.Rounded.TurnRight
    Maneuver.TURN_SLIGHT_LEFT, Maneuver.ON_RAMP_SLIGHT_LEFT, Maneuver.OFF_RAMP_SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    Maneuver.TURN_SLIGHT_RIGHT, Maneuver.ON_RAMP_SLIGHT_RIGHT, Maneuver.OFF_RAMP_SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    Maneuver.TURN_SHARP_LEFT, Maneuver.ON_RAMP_SHARP_LEFT, Maneuver.OFF_RAMP_SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    Maneuver.TURN_SHARP_RIGHT, Maneuver.ON_RAMP_SHARP_RIGHT, Maneuver.OFF_RAMP_SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    Maneuver.TURN_U_TURN_COUNTERCLOCKWISE, Maneuver.ON_RAMP_U_TURN_COUNTERCLOCKWISE,
    Maneuver.OFF_RAMP_U_TURN_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_U_TURN_COUNTERCLOCKWISE -> Icons.Rounded.UTurnLeft
    Maneuver.TURN_U_TURN_CLOCKWISE, Maneuver.ON_RAMP_U_TURN_CLOCKWISE,
    Maneuver.OFF_RAMP_U_TURN_CLOCKWISE, Maneuver.ROUNDABOUT_U_TURN_CLOCKWISE -> Icons.Rounded.UTurnRight
    Maneuver.FORK_LEFT -> Icons.Rounded.ForkLeft
    Maneuver.FORK_RIGHT -> Icons.Rounded.ForkRight
    Maneuver.MERGE_LEFT, Maneuver.MERGE_RIGHT, Maneuver.MERGE_UNSPECIFIED -> Icons.Rounded.Merge
    Maneuver.ON_RAMP_LEFT, Maneuver.ON_RAMP_KEEP_LEFT, Maneuver.OFF_RAMP_LEFT, Maneuver.OFF_RAMP_KEEP_LEFT -> Icons.Rounded.RampLeft
    Maneuver.ON_RAMP_RIGHT, Maneuver.ON_RAMP_KEEP_RIGHT, Maneuver.OFF_RAMP_RIGHT, Maneuver.OFF_RAMP_KEEP_RIGHT,
    Maneuver.ON_RAMP_UNSPECIFIED, Maneuver.OFF_RAMP_UNSPECIFIED -> Icons.Rounded.RampRight
    Maneuver.ROUNDABOUT_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_LEFT_COUNTERCLOCKWISE,
    Maneuver.ROUNDABOUT_SLIGHT_LEFT_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_SHARP_LEFT_COUNTERCLOCKWISE,
    Maneuver.ROUNDABOUT_STRAIGHT_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_EXIT_COUNTERCLOCKWISE,
    Maneuver.ROUNDABOUT_RIGHT_COUNTERCLOCKWISE, Maneuver.ROUNDABOUT_SLIGHT_RIGHT_COUNTERCLOCKWISE,
    Maneuver.ROUNDABOUT_SHARP_RIGHT_COUNTERCLOCKWISE -> Icons.Rounded.RoundaboutLeft
    Maneuver.ROUNDABOUT_CLOCKWISE, Maneuver.ROUNDABOUT_LEFT_CLOCKWISE, Maneuver.ROUNDABOUT_SLIGHT_LEFT_CLOCKWISE,
    Maneuver.ROUNDABOUT_SHARP_LEFT_CLOCKWISE, Maneuver.ROUNDABOUT_STRAIGHT_CLOCKWISE,
    Maneuver.ROUNDABOUT_EXIT_CLOCKWISE, Maneuver.ROUNDABOUT_RIGHT_CLOCKWISE,
    Maneuver.ROUNDABOUT_SLIGHT_RIGHT_CLOCKWISE, Maneuver.ROUNDABOUT_SHARP_RIGHT_CLOCKWISE -> Icons.Rounded.RoundaboutRight
    Maneuver.DESTINATION, Maneuver.DESTINATION_LEFT, Maneuver.DESTINATION_RIGHT -> Icons.Rounded.Flag
    else -> Icons.Rounded.Straight
}
