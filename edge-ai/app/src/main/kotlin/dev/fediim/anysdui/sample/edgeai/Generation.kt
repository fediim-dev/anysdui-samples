package dev.fediim.anysdui.sample.edgeai

import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import dev.fediim.anysdui.protocol.A2uiMessage

/** What one model answer becomes. */
sealed interface Generated {
    /** Messages ready for a surface, with the mechanical [repairs] it needed (none when empty). */
    data class Screen(val messages: List<A2uiMessage>, val repairs: List<String>) : Generated

    /** Nothing to show: the [Judge] outcome and its first error. */
    data class Refused(val outcome: String, val reason: String) : Generated
}

/**
 * Turns a model answer into messages, the way the app does on the device. No Android import, so the
 * JVM tests run it over the recorded answers.
 */
object Generation {
    /**
     * Judges [answer] with a fresh processor from [checker] (a processor remembers the surfaces it
     * has seen, so each check needs its own), then the same answer after each mechanical repair in turn:
     * [Judge.normalizeVersion], then [Judge.flatten] as well. The first `valid` one is shown; when
     * none is, the original answer's outcome is returned. The repairs never invent content.
     */
    fun prepare(checker: () -> A2uiRequestProcessor, answer: String): Generated {
        val versioned = Judge.normalizeVersion(answer)
        val version = if (versioned != answer) listOf("version") else emptyList()
        val candidates =
            listOf(
                answer to emptyList(),
                versioned to version,
                Judge.flatten(versioned) to version + "flatten",
            )
        for ((text, repairs) in candidates) {
            if (text != null && Judge.judge(checker(), text).first == "valid") {
                return Generated.Screen(messagesOf(checker, text), repairs)
            }
        }
        val (outcome, reason) = Judge.judge(checker(), answer)
        return Generated.Refused(outcome, reason)
    }

    private fun messagesOf(checker: () -> A2uiRequestProcessor, answer: String): List<A2uiMessage> =
        checker().parseResponse(answer).filterIsInstance<A2uiPart>().flatMap { it.a2ui }
}
