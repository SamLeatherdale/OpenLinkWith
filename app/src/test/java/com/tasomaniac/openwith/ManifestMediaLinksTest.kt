package com.tasomaniac.openwith

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestMediaLinksTest {

    @Test
    fun everyIntentFilterWithPathPatternDeclaresHost() {
        val manifest = resolveAppFile("src/main/AndroidManifest.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val filters = doc.getElementsByTagName("intent-filter")

        var pathPatternFilterCount = 0
        for (i in 0 until filters.length) {
            val filter = filters.item(i) as Element
            val dataNodes = filter.getElementsByTagName("data")
            val hasPathPattern = (0 until dataNodes.length).any { j ->
                dataNodes.item(j).attributes.getNamedItem("android:pathPattern") != null
            }
            if (hasPathPattern) {
                pathPatternFilterCount++
                val hasHost = (0 until dataNodes.length).any { j ->
                    !dataNodes.item(j).attributes.getNamedItem("android:host")?.nodeValue.isNullOrBlank()
                }
                assertThat(hasHost)
                    .withFailMessage("intent-filter with android:pathPattern must also declare android:host")
                    .isTrue()
            }
        }

        assertThat(pathPatternFilterCount).isGreaterThan(0)
    }

    private fun resolveAppFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        return File("app/$relativePath")
    }
}
