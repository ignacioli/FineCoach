// fictional-data: none; checks the app icon assets only.
package com.ignacioli.finecoach

import java.io.File
import java.security.MessageDigest
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

/** AD-04 stage B adaptive icon (design/design-system/README.md §9.2). */
class AppIconAssetTests {
    private fun assertSamples(image: java.awt.image.BufferedImage) {
        for ((x, y) in listOf(0 to 0, image.width - 1 to 0, 0 to image.height - 1, image.width - 1 to image.height - 1))
            assertEquals(0, image.getRGB(x, y) ushr 24)
        assertEquals(255, image.getRGB(image.width / 2, image.height / 2) ushr 24)
    }
    private fun densitySamples(density: String) = assertSamples(requireNotNull(ImageIO.read(File(res, "mipmap-$density/ic_launcher_foreground.png"))))
    @Test fun mdpiSamples() = densitySamples("mdpi")
    @Test fun hdpiSamples() = densitySamples("hdpi")
    @Test fun xhdpiSamples() = densitySamples("xhdpi")
    @Test fun xxhdpiSamples() = densitySamples("xxhdpi")
    @Test fun xxxhdpiSamples() = densitySamples("xxxhdpi")
    @Test fun sampleChecksRejectInMemoryCornerAndCenterCorruption() {
        for (density in densities.keys) {
            val source = requireNotNull(ImageIO.read(File(res, "mipmap-$density/ic_launcher_foreground.png")))
            for ((x, y) in listOf(0 to 0, source.width - 1 to 0, 0 to source.height - 1,
                source.width - 1 to source.height - 1, source.width / 2 to source.height / 2)) {
                val image = java.awt.image.BufferedImage(source.width, source.height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                image.setRGB(0, 0, source.width, source.height, source.getRGB(0, 0, source.width, source.height, null, 0, source.width), 0, source.width)
                image.setRGB(x, y, source.getRGB(x, y) xor (255 shl 24))
                assertThrows(AssertionError::class.java) { assertSamples(image) }
            }
        }
    }
    private val app = File(requireNotNull(System.getProperty("finecoach.storageProjectDirectory")))
    private val root = app.parentFile.parentFile
    private val res = File(app, "src/main/res")
    private val androidNS = "http://schemas.android.com/apk/res/android"
    private val densities = linkedMapOf("mdpi" to 108, "hdpi" to 162, "xhdpi" to 216, "xxhdpi" to 324, "xxxhdpi" to 432)
    private fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    private fun xml(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(file).documentElement

    @Test fun manifestUsesTheAdaptiveIconWithoutRoundOrLegacyVariants() {
        val application = xml(File(app, "src/main/AndroidManifest.xml")).getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals("@mipmap/ic_launcher", application.getAttributeNS(androidNS, "icon"))
        assertFalse("README §9.2: no roundIcon", application.hasAttributeNS(androidNS, "roundIcon"))
        val icon = xml(File(res, "mipmap-anydpi/ic_launcher.xml"))
        assertEquals("adaptive-icon", icon.tagName)
        val layers = (0 until icon.childNodes.length).map { icon.childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>()
            .associate { it.tagName to it.getAttributeNS(androidNS, "drawable") }
        assertEquals(mapOf("background" to "@color/ic_launcher_background", "foreground" to "@mipmap/ic_launcher_foreground"), layers)
        val legacy = res.listFiles().orEmpty().filter { it.name.startsWith("mipmap") }.flatMap { it.listFiles().orEmpty().toList() }
            .map { "${it.parentFile.name}/${it.name}" }.toSet()
        assertEquals(densities.keys.map { "mipmap-$it/ic_launcher_foreground.png" }.toSet() + "mipmap-anydpi/ic_launcher.xml", legacy)
    }

    @Test fun densityCopiesMatchTheGeneratedMasterAndSizes() {
        val sums = File(root, "design/design-system/assets/app-icon-android-b.sha256").readLines()
            .associate { it.substringAfter("  ") to it.substringBefore("  ") }
        assertEquals(7, sums.size)
        for (path in listOf("design/design-system/assets/app-icon-light.png", "design/design-system/assets/app-icon-android-foreground-b.png"))
            assertEquals(path, sums.getValue(path), digest(File(root, path)))
        for ((density, size) in densities) {
            val path = "android/app/src/main/res/mipmap-$density/ic_launcher_foreground.png"
            assertEquals(path, sums.getValue(path), digest(File(root, path)))
            val image = requireNotNull(ImageIO.read(File(root, path)))
            assertEquals(path, size, image.width); assertEquals(path, size, image.height)
            assertTrue(path, image.colorModel.hasAlpha())
        }
    }

    @Test fun foregroundKeepsTheIconInTheCentral72dpWithTransparentMargins() {
        val master = requireNotNull(ImageIO.read(File(root, "design/design-system/assets/app-icon-android-foreground-b.png")))
        assertEquals(1536, master.width); assertEquals(1536, master.height)
        val inset = 256 // 18dp of 108dp on a 1536 px canvas
        for (p in listOf(0 to 0, inset - 1 to 768, 1535 to 1535, 768 to inset - 1, 1536 - inset to 768))
            assertEquals("margin $p", 0, master.getRGB(p.first, p.second) ushr 24)
        for (p in listOf(inset to inset, 1535 - inset to inset, 768 to 768))
            assertEquals("icon $p", 255, master.getRGB(p.first, p.second) ushr 24)
    }

    @Test fun backgroundColourIsTheSampledEdgeOfTheLightIcon() {
        val source = requireNotNull(ImageIO.read(File(root, "design/design-system/assets/app-icon-light.png")))
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in 0 until 8) for (x in 0 until source.width) { val c = source.getRGB(x, y); r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++ }
        val sampled = "#%02X%02X%02X".format(Math.round(r.toDouble() / n), Math.round(g.toDouble() / n), Math.round(b.toDouble() / n))
        val colour = xml(File(res, "values/ic_launcher_colors.xml")).getElementsByTagName("color").item(0) as org.w3c.dom.Element
        assertEquals("ic_launcher_background", colour.getAttribute("name"))
        assertEquals(sampled, colour.textContent.trim())
    }
}
