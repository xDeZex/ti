package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import orrery.app.ui.design.SecondaryButton
import orrery.catalog.RollType

/** Space cannon are no part of a round, and nobody has to fire them. So in Fast as well each side is asked. */
internal val Moment.Ready.isCannon: Boolean get() = roll == RollType.SpaceCannon

/** The other answer of a side that can fire its space cannon; null when it rolls for something else. */
internal fun holdFire(course: Course, onCourse: (Course) -> Unit, moment: Moment.Ready): (@Composable () -> Unit)? {
    if (!moment.isCannon) return null
    return { SecondaryButton("Hold fire", { onCourse(course.act(course.now.holding(moment.due))) }) }
}
