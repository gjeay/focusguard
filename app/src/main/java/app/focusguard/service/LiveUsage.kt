package app.focusguard.service

import app.focusguard.rules.RuleUsage
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Live usage per rule, published by the accessibility service on each tick, shown on the rule cards. */
@Singleton
class LiveUsage @Inject constructor() {
    private val _usage = MutableStateFlow<Map<Long, RuleUsage>>(emptyMap())
    val usage: StateFlow<Map<Long, RuleUsage>> = _usage.asStateFlow()

    fun publish(usage: Map<Long, RuleUsage>) {
        if (usage != _usage.value) _usage.value = usage
    }
}
