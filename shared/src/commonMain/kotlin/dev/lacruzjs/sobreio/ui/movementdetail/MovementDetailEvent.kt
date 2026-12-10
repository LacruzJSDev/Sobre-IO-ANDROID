package dev.lacruzjs.sobreio.ui.movementdetail

sealed interface MovementDetailEvent {
    /** Load again; sent each time the screen is shown (also when coming back from the form). */
    data object Refresh : MovementDetailEvent

    /** Try again after a failed load. */
    data object Retry : MovementDetailEvent

    /** The menu's Delete: the ViewModel hands the movement to the screen below, the Route closes the detail. */
    data object DeleteClicked : MovementDetailEvent

    /** Navigation, handled by the Route: the ViewModel ignores them. */
    data object BackClicked : MovementDetailEvent
    data object EditClicked : MovementDetailEvent
    data object DuplicateClicked : MovementDetailEvent
    data object AccountClicked : MovementDetailEvent
    data object CounterAccountClicked : MovementDetailEvent
    data object EnvelopeClicked : MovementDetailEvent
    data object OriginClicked : MovementDetailEvent
}
