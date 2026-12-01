package ru.hiro.manager

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class HiroCallContactDirectoryTest {
    @Before fun prepare() {
        HiroCallContactDirectory.activate(null)
        HiroCallContactDirectory.activate("manager-A")
    }

    @After fun reset() {
        HiroCallContactDirectory.activate(null)
    }

    private val client = HiroClient("+74994903368", "Клиент компании", emptyList())
    private val personal = HiroPersonalContact("+74994903368", "Личное имя")
    private val second = HiroPersonalContact("+79261234567", "Контакт менеджера")

    @Test fun callerFormatsAreNormalizedToTheSameNumber() {
        val canonical = "+74994903368"
        for (raw in listOf(
            "+74994903368", "74994903368", "84994903368",
            "tel:+74994903368", "sip:+74994903368@company.invalid",
            "SIP:74994903368@pbx.invalid;user=phone",
            "sips:%2B74994903368@pbx.invalid",
            "+7 (499) 490-33-68"
        )) {
            assertEquals(raw, canonical, canonicalCallerNumber(raw))
        }
        assertEquals(canonical, canonicalCallerNumber("4994903368", "+7"))
        assertNull(canonicalCallerNumber("4994903368"))
        assertNull(canonicalCallerNumber("sip:anonymous@anonymous.invalid"))
        assertNull(canonicalCallerNumber("tel:*100#"))
        assertEquals("+74994903369", canonicalCallerNumber("+74994903369"))
    }

    @Test fun sharedClientTakesPrecedenceOverManagersPrivateBook() {
        HiroCallContactDirectory.publish("manager-A", listOf(client), listOf(personal, second))
        assertEquals("Клиент компании", HiroCallContactDirectory.lookup("sip:84994903368@pbx.invalid"))
        assertEquals("Контакт менеджера", HiroCallContactDirectory.lookup("sip:+79261234567@pbx.invalid"))
        assertNull(HiroCallContactDirectory.lookup("sip:+79261234568@pbx.invalid"))
    }

    @Test fun signOutErasesPrivateNamesAndRejectsLateResponsesFromPreviousManager() {
        HiroCallContactDirectory.publish("manager-A", emptyList(), listOf(second))
        assertEquals("Контакт менеджера", HiroCallContactDirectory.lookup("+79261234567"))
        HiroCallContactDirectory.activate(null)
        assertNull(HiroCallContactDirectory.lookup("+79261234567"))
        HiroCallContactDirectory.activate("manager-B")
        HiroCallContactDirectory.publish("manager-A", emptyList(), listOf(second))
        assertNull("late response from manager A was disclosed to B",
            HiroCallContactDirectory.lookup("+79261234567"))
        HiroCallContactDirectory.publish("manager-B", emptyList(),
            listOf(HiroPersonalContact("+79261234567", "Контакт другого менеджера")))
        assertEquals("Контакт другого менеджера", HiroCallContactDirectory.lookup("+79261234567"))
    }

    @Test fun malformedNamesAreNotRenderedInCallerOverlay() {
        HiroCallContactDirectory.publish("manager-A",
            listOf(HiroClient("+74994903368", "Клиент\nс переводом строки", emptyList())),
            emptyList())
        assertFalse(HiroCallContactDirectory.lookup("+74994903368")!!.contains("\n"))
    }

    @Test fun nativeCallUiAndTelecomUseTheSameServerDirectory() {
        val src = "src/main/kotlin/ru/hiro/manager/"
        val ui = File(src + "MainScreen.kt").readText()
        val telecom = File(src + "ConnectionService.kt").readText()
        val service = File(src + "BaresipService.kt").readText()
        val auth = File(src + "HiroAuthViewModel.kt").readText()
        assertTrue(ui.contains("val callerNames by HiroCallContactDirectory.names.collectAsState()"))
        assertTrue(ui.contains("currentCallContactName(ctx,call)"))
        assertTrue(ui.contains("val number=currentCallNumber(call)"))
        assertTrue(telecom.contains("connection.watchCallerName("))
        assertTrue(service.contains("handleIncomingCall(call, refreshOnly = true)"))
        assertTrue(service.contains("if (!refreshOnly && call !is Call.ExternalCall"))
        assertTrue(service.contains("if (!refreshOnly) postServiceEvent(ServiceEvent("))
        assertTrue(service.contains("HiroCallContactDirectory.lookup(peerUri, account.countryCode)"))
        assertTrue(auth.contains("HiroCallContactDirectory.activate(null)"))
        assertTrue(service.contains("private fun startCallerNameSync()"))
        assertTrue(service.contains("val store = HiroSessionStore(this@BaresipService)"))
        assertTrue(service.contains("client.personalContacts(session, personalContactSourceId()).contacts"))
        assertTrue(service.contains("client.clients(session).clients"))
        assertTrue(service.contains("latest?.sessionId == original.sessionId"))
        val editor = File(src + "ClientDirectoryScreen.kt").readText()
        assertTrue(editor.contains("HiroCallContactDirectory.publish(account, directory.clients, personal)"))
        assertTrue(service.contains("HiroCallContactDirectory.refresh()"))
    }
}
