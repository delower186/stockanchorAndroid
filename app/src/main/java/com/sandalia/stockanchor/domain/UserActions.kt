package com.sandalia.stockanchor.domain

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Core business actions, announced only after they were saved (never on failure or cancel). [isBreak]: the user has
 * finished a task and is about to move on, a natural pause.
 */
enum class UserAction(val isBreak: Boolean) {
    SALE(true),
    PURCHASE(true),
    PAYMENT(false),
    PRODUCT_ADDED(false),
    TRANSFER(false),
}

/**
 * Where the repository announces completed actions. Whoever listens (onboarding, the ad frequency rules) stays out of
 * the business code, and a sale or purchase never waits for them.
 */
class UserActions {
    private val _events = MutableSharedFlow<UserAction>(extraBufferCapacity = 16)
    val events: SharedFlow<UserAction> = _events

    fun completed(action: UserAction) {
        _events.tryEmit(action)
    }

    private val _started = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    /** The user began another task (the first item went into a sale or purchase): any pause is over. */
    val started: SharedFlow<Unit> = _started

    fun taskStarted() {
        _started.tryEmit(Unit)
    }
}
