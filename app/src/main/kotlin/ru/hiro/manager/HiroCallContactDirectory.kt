package ru.hiro.manager

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Per-signed-in-user, in-memory caller names for live SIP/Telecom UI.
 *
 * The shared client book and the signed-in manager's private address book
 * must never be merged into a global organization-wide contact store.
 * No contact names or account credentials are persisted by this cache.
 */
internal data class HiroCallerNames(
    val accountKey: String? = null,
    val shared: Map<String, String> = emptyMap(),
    val personal: Map<String, String> = emptyMap()
) {
    fun find(raw: String, countryCode: String = ""): String? {
        val number = canonicalCallerNumber(raw, countryCode) ?: return null
        return shared[number]?.takeIf { it.isNotBlank() }
            ?: personal[number]?.takeIf { it.isNotBlank() }
    }
}

/** SIP user part, tel URI, +E164 and Russian domestic 7/8 numbers. */
internal fun canonicalCallerNumber(raw: String, countryCode: String = ""): String? {
    val value = raw.trim()
        .replace(Regex("^(sips?:|tel:)", RegexOption.IGNORE_CASE), "")
        .substringBefore('@')
        .substringBefore(';')
        .substringBefore('?')
        .replace("%2B", "+", ignoreCase = true)
    val direct = normalizeClientNumber(value)
    if (direct != null) return direct
    val local = value.replace(Regex("[ ()-]"), "")
    return if (countryCode == "+7" && local.matches(Regex("[0-9]{10}")))
        normalizeClientNumber("+7$local")
    else null
}

internal object HiroCallContactDirectory {
    private val mutableNames = MutableStateFlow(HiroCallerNames())
    val names: StateFlow<HiroCallerNames> = mutableNames
    val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    @Synchronized
    fun activate(account: String?) {
        if (mutableNames.value.accountKey != account)
            mutableNames.value = HiroCallerNames(accountKey = account)
    }

    @Synchronized
    fun publish(account: String, clients: List<HiroClient>, privateContacts: List<HiroPersonalContact>) {
        if (mutableNames.value.accountKey != account) return
        fun validName(raw: String) = raw.trim().replace(Regex("[\r\n\u0000]"), " ").take(256)
        val common = clients.mapNotNull { client ->
            normalizeClientNumber(client.number)?.let { it to validName(client.name) }
        }.filter { it.second.isNotBlank() }.toMap()
        val personal = privateContacts.mapNotNull { contact ->
            normalizeClientNumber(contact.number)?.let { it to validName(contact.name) }
        }.filter { it.second.isNotBlank() }.toMap()
        mutableNames.value = HiroCallerNames(account, common, personal)
    }

    fun lookup(raw: String, countryCode: String = ""): String? =
        mutableNames.value.find(raw, countryCode)

    fun refresh() { refreshRequests.trySend(Unit) }
}
