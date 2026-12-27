package com.tasomaniac.openwith

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalesConfigTest {

    @Test
    fun localesConfigMatchesGradleLocaleFilters() {
        val buildGradle = resolveAppFile("build.gradle").readText()
        val filterBlock = Regex("""localeFilters\s*\+=\s*\[([^\]]+)]""").find(buildGradle)
            ?: error("Could not find localeFilters in app/build.gradle")
        val gradleLocales = Regex("""'([^']+)'""")
            .findAll(filterBlock.groupValues[1])
            .map { it.groupValues[1].replace("-r", "-") }
            .toSet()

        val localesXml = resolveAppFile("src/main/res/xml/locales_config.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(localesXml)
        val nodes = doc.getElementsByTagName("locale")
        val xmlLocales = (0 until nodes.length)
            .map { nodes.item(it).attributes.getNamedItem("android:name").nodeValue }
            .toSet()

        assertThat(xmlLocales).isEqualTo(gradleLocales)
    }

    private fun resolveAppFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        return File("app/$relativePath")
    }
}
