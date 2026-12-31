package com.app.deadlyloudmouthdice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Resource-parity regression gate for QUIP-03 / UX-05.
 *
 * `selectQuip` splits `dice_quips` in six equal parts, one per face — if the PT-BR and EN arrays
 * ever drift in length, the SAME rollHash maps to a DIFFERENT joke depending on device
 * locale, silently breaking QUIP-02's "same roll -> same verifiable quip" contract. This
 * test parses both `strings.xml` files directly off disk (JDK `DocumentBuilderFactory`,
 * zero new Gradle dependency — no Robolectric in this project) and fails loudly on any
 * future one-locale-only edit.
 *
 * Gradle unit tests run with cwd = the module directory (`app/`), so paths are relative
 * to `app/`, not the repo root.
 */
class StringsParityTest {

    private val ptBrFile = File("src/main/res/values/strings.xml")
    private val enFile = File("src/main/res/values-en/strings.xml")

    /** Parses a `strings.xml` file into (set of all `<string name>` values, dice_quips item count). */
    private fun parseStrings(file: File): Pair<Set<String>, Int> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

        val stringNodes = doc.getElementsByTagName("string")
        val names = (0 until stringNodes.length)
            .map { stringNodes.item(it) }
            .mapNotNull { it.attributes?.getNamedItem("name")?.nodeValue }
            .toSet()

        val arrayNodes = doc.getElementsByTagName("string-array")
        val diceQuipsArray = (0 until arrayNodes.length)
            .map { arrayNodes.item(it) }
            .firstOrNull { it.attributes?.getNamedItem("name")?.nodeValue == "dice_quips" }
            ?: error("dice_quips string-array not found in ${file.path}")

        val itemCount = diceQuipsArray.childNodes.let { children ->
            (0 until children.length).count { children.item(it).nodeName == "item" }
        }

        return names to itemCount
    }

    @Test
    fun ptBrDiceQuips_hasThreeItemsPerFace() {
        val (_, count) = parseStrings(ptBrFile)
        assertEquals(18, count)
    }

    @Test
    fun enDiceQuips_hasThreeItemsPerFace() {
        val (_, count) = parseStrings(enFile)
        assertEquals(18, count)
    }

    @Test
    fun ptBrAndEn_haveIdenticalStringKeySets() {
        val (ptBrNames, _) = parseStrings(ptBrFile)
        val (enNames, _) = parseStrings(enFile)
        assertEquals(ptBrNames, enNames)
    }
}
