package cn.edu.xyc.campus.walk

sealed interface WalkEntry {
    data object Browse : WalkEntry
    data class Classroom(val building: String, val room: String) : WalkEntry
}

enum class Turn { LEFT, RIGHT, FINISH }
enum class Kind { STUDY, LIBRARY, FOOD, SPORT, DORM, GATE, PIN }

data class WalkPlace(
    val id: String,
    val name: String,
    val entrance: String,
    val kind: Kind,
    val room: String? = null,
)

data class WalkRoute(val meters: Int, val seconds: Int) {
    val minutes get() = (seconds + 59) / 60
}

enum class Phase { BROWSE, NEED_ORIGIN, PLANNING, FAILED, PREVIEW, STARTING, GUIDING, ARRIVED }

data class WalkUiState(
    val phase: Phase = Phase.BROWSE,
    val destination: WalkPlace? = null,
    /** null means use the current location, not a manually picked starting point. */
    val origin: WalkPlace? = null,
    val route: WalkRoute? = null,
    val requestId: Long = 0,
    // Search floats above the existing screen. Cancelling it restores the exact route.
    val search: WalkEvent.Search? = null,
    val confirmEnd: Boolean = false,
    val locationAvailable: Boolean = true,
) {
    val canStart get() = phase == Phase.PREVIEW && route != null && locationAvailable && origin == null && search == null
}

sealed interface WalkEvent {
    data class Search(val origin: Boolean = false) : WalkEvent
    data class Select(val place: WalkPlace) : WalkEvent
    data class RouteReady(val requestId: Long, val meters: Int, val seconds: Int) : WalkEvent
    data class RouteFailed(val requestId: Long) : WalkEvent
    data object LocationUnavailable : WalkEvent
    data object Retry : WalkEvent
    data object UseLocation : WalkEvent
    data object StartTapped : WalkEvent
    data object Started : WalkEvent
    data object Arrived : WalkEvent
    data object Back : WalkEvent
    data object End : WalkEvent
}

enum class WalkCommand { StartGps, Close }

data class WalkTransition(val state: WalkUiState, val commands: List<WalkCommand> = emptyList())

/** A completed calculation can update the preview, never issue a navigation command. */
fun reduce(state: WalkUiState, event: WalkEvent): WalkTransition = with(state) {
    fun stay() = WalkTransition(state)
    fun plan(to: WalkPlace?, from: WalkPlace?, located: Boolean = locationAvailable): WalkTransition {
        if (to == null || to.id == from?.id) return stay()
        val next = if (!located && from == null) Phase.NEED_ORIGIN else Phase.PLANNING
        return WalkTransition(WalkUiState(next, to, from, requestId = requestId + 1, locationAvailable = located))
    }
    fun current(id: Long) = phase == Phase.PLANNING && id == requestId

    if (phase == Phase.GUIDING || phase == Phase.STARTING) {
        return when {
            event == WalkEvent.Back -> WalkTransition(copy(confirmEnd = !confirmEnd))
            event == WalkEvent.End && confirmEnd -> WalkTransition(copy(phase = Phase.PREVIEW, confirmEnd = false))
            event == WalkEvent.Started && phase == Phase.STARTING -> WalkTransition(copy(phase = Phase.GUIDING))
            event == WalkEvent.Arrived && phase == Phase.GUIDING ->
                WalkTransition(copy(phase = Phase.ARRIVED, confirmEnd = false))
            else -> stay()
        }
    }
    when (event) {
        is WalkEvent.Search -> if (event.origin && destination == null) stay() else WalkTransition(copy(search = event))
        is WalkEvent.Select -> if (search?.origin == true) plan(destination, event.place) else plan(event.place, origin)
        WalkEvent.UseLocation -> plan(destination, null, located = true)
        WalkEvent.LocationUnavailable -> if (destination == null) WalkTransition(copy(locationAvailable = false))
            else plan(destination, null, located = false)
        WalkEvent.Retry -> if (phase == Phase.FAILED) plan(destination, origin) else stay()
        is WalkEvent.RouteReady -> when {
            !current(event.requestId) -> stay()
            event.meters <= 0 || event.seconds <= 0 -> WalkTransition(copy(phase = Phase.FAILED))
            else -> WalkTransition(copy(phase = Phase.PREVIEW, route = WalkRoute(event.meters, event.seconds)))
        }
        is WalkEvent.RouteFailed -> if (current(event.requestId)) WalkTransition(copy(phase = Phase.FAILED)) else stay()
        WalkEvent.StartTapped -> if (canStart) {
            WalkTransition(copy(phase = Phase.STARTING), listOf(WalkCommand.StartGps))
        } else stay()
        WalkEvent.Back -> when {
            search != null -> WalkTransition(copy(search = null))
            phase == Phase.BROWSE -> WalkTransition(state, listOf(WalkCommand.Close))
            else -> WalkTransition(WalkUiState(requestId = requestId + 1, locationAvailable = locationAvailable))
        }
        WalkEvent.Started, WalkEvent.Arrived, WalkEvent.End -> stay()
    }
}
