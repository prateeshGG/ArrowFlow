package com.arrowflow.e2e.jvm.f01boundaries

import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class M1ComplianceAndL10nTest {
    @Test
    fun `T1-F22-01 EN and HI strings and plurals have 100 percent key and placeholder parity`() {
        val root = E2ePaths.repoRoot()
        val enStrings = parseResourceEntries(File(root, "app/src/main/res/values/strings.xml"), "string")
        val hiStrings = parseResourceEntries(File(root, "app/src/main/res/values-hi/strings.xml"), "string")
        assertThat(enStrings).isNotEmpty()
        assertThat(hiStrings.keys).containsExactlyElementsIn(enStrings.keys)
        enStrings.forEach { (key, enValue) ->
            val hiValue = hiStrings.getValue(key)
            assertThat(hiValue.trim()).isNotEmpty()
            assertThat(extractFormatSpecs(hiValue)).isEqualTo(extractFormatSpecs(enValue))
        }

        val enPlurals = parsePluralsEntries(File(root, "app/src/main/res/values/plurals.xml"))
        val hiPlurals = parsePluralsEntries(File(root, "app/src/main/res/values-hi/plurals.xml"))
        assertThat(enPlurals).isNotEmpty()
        assertThat(hiPlurals.keys).containsExactlyElementsIn(enPlurals.keys)
        enPlurals.forEach { (key, enQuantities) ->
            val hiQuantities = hiPlurals.getValue(key)
            assertThat(hiQuantities.keys).containsExactlyElementsIn(enQuantities.keys)
            enQuantities.forEach { (q, enText) ->
                val hiText = hiQuantities.getValue(q)
                assertThat(hiText.trim()).isNotEmpty()
                assertThat(extractFormatSpecs(hiText)).isEqualTo(extractFormatSpecs(enText))
            }
        }

        val localesXml = File(root, "app/src/main/res/xml/locales_config.xml").readText(Charsets.UTF_8)
        assertThat(localesXml).contains("\"en\"")
        assertThat(localesXml).contains("\"hi\"")
    }

    @Test
    fun `T2-F14-03 backup rules allowlist only datastore and exclude sensitive tokens`() {
        val root = E2ePaths.repoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertThat(manifest).contains("@xml/full_backup_content")
        assertThat(manifest).contains("@xml/data_extraction_rules")

        val fullBackup = File(root, "app/src/main/res/xml/full_backup_content.xml").readText(Charsets.UTF_8)
        val dataExtraction = File(root, "app/src/main/res/xml/data_extraction_rules.xml").readText(Charsets.UTF_8)
        listOf(fullBackup, dataExtraction).forEach { xml ->
            assertThat(xml).contains("path=\"datastore/\"")
            assertThat(xml).doesNotContain("domain=\"sharedpref\"")
            assertThat(xml).doesNotContain("domain=\"database\"")
        }
    }

    @Test
    fun `T2-F23-01 static repository scan finds zero embedded secrets or private keys`() {
        val root = E2ePaths.repoRoot()
        val secretPatterns =
            listOf(
                Regex("""AKIA[0-9A-Z]{16}"""),
                Regex("""-----BEGIN (?:RSA |EC |DSA )?PRIVATE KEY-----"""),
                Regex(""""type"\s*:\s*"service_account""""),
                Regex(""""private_key"\s*:\s*"-----BEGIN"""),
            )
        val scanRoots = listOf("app", "core", "feature", "server", "tools").map { File(root, it) }
        val allowedExts = setOf("kt", "java", "xml", "json", "properties", "yml", "yaml", "pro")
        val findings = mutableListOf<String>()

        scanRoots.forEach { dir ->
            dir
                .walkTopDown()
                .filter {
                    it.isFile &&
                        !it.path.contains("${File.separator}build${File.separator}") &&
                        it.extension in allowedExts
                }.forEach { file ->
                    val content = file.readText(Charsets.UTF_8)
                    secretPatterns.forEach { pattern ->
                        if (pattern.containsMatchIn(content)) {
                            findings += "${file.path}:${pattern.pattern}"
                        }
                    }
                }
        }
        assertThat(findings).isEmpty()
    }

    private fun parseResourceEntries(
        file: File,
        tagName: String,
    ): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tagName)
        val map = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            map[el.getAttribute("name")] = el.textContent
        }
        return map
    }

    private fun parsePluralsEntries(file: File): Map<String, Map<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("plurals")
        val result = LinkedHashMap<String, Map<String, String>>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val items = el.getElementsByTagName("item")
            val qtyMap = LinkedHashMap<String, String>()
            for (j in 0 until items.length) {
                val itemEl = items.item(j) as Element
                qtyMap[itemEl.getAttribute("quantity")] = itemEl.textContent
            }
            result[el.getAttribute("name")] = qtyMap
        }
        return result
    }

    private fun extractFormatSpecs(text: String): List<String> =
        Regex("""%(?:\d+\$)?[dsf]""").findAll(text).map { it.value }.toList()
}
