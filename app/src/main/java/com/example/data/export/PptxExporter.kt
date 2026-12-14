package com.example.data.export

import android.content.Context
import com.example.domain.PresentationSlide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PptxExporter(private val context: Context) {

    data class ThemePalette(
        val bgHex: String,
        val titleHex: String,
        val bodyHex: String,
        val accentHex: String
    )

    private fun paletteForTheme(themeName: String): ThemePalette = when {
        themeName.contains("Dark", ignoreCase = true) -> ThemePalette(
            bgHex = "0B1630",
            titleHex = "FFFFFF",
            bodyHex = "E2E8F0",
            accentHex = "3B82F6"
        )
        themeName.contains("Acad", ignoreCase = true) -> ThemePalette(
            bgHex = "F8FAFC",
            titleHex = "0B1630",
            bodyHex = "1E293B",
            accentHex = "4F46E5"
        )
        else -> ThemePalette(
            bgHex = "FFFFFF",
            titleHex = "1D4ED8",
            bodyHex = "0F172A",
            accentHex = "7C3AED"
        )
    }

    suspend fun exportSlidesToPptx(
        deckId: String,
        deckTitle: String,
        themeName: String,
        slides: List<PresentationSlide>
    ): File = withContext(Dispatchers.IO) {
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = deckTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "slides" }
        val outFile = File(exportsDir, "VideoMind_${safeName}_$deckId.pptx")
        val palette = paletteForTheme(themeName)

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeEntry(zip, "[Content_Types].xml", contentTypesXml(slides.size))
            writeEntry(zip, "_rels/.rels", rootRelsXml())
            writeEntry(zip, "ppt/presentation.xml", presentationXml(slides.size))
            writeEntry(zip, "ppt/_rels/presentation.xml.rels", presentationRelsXml(slides.size))
            writeEntry(zip, "ppt/slideMasters/slideMaster1.xml", slideMasterXml())
            writeEntry(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", slideMasterRelsXml())
            writeEntry(zip, "ppt/slideLayouts/slideLayout1.xml", slideLayoutXml())
            writeEntry(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", slideLayoutRelsXml())
            writeEntry(zip, "ppt/theme/theme1.xml", themeXml())

            slides.forEachIndexed { idx, slide ->
                val num = idx + 1
                writeEntry(zip, "ppt/slides/slide$num.xml", slideXml(slide, palette))
                writeEntry(zip, "ppt/slides/_rels/slide$num.xml.rels", slideRelsXml())
            }
        }
        outFile
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun esc(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun contentTypesXml(slideCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        appendLine("""  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        appendLine("""  <Default Extension="xml" ContentType="application/xml"/>""")
        appendLine("""  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
        appendLine("""  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
        appendLine("""  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
        appendLine("""  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
        for (i in 1..slideCount) {
            appendLine("""  <Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
        }
        appendLine("""</Types>""")
    }

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
        </Relationships>
    """.trimIndent()

    private fun presentationXml(slideCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
        appendLine("""  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
        appendLine("""  <p:sldIdLst>""")
        for (i in 1..slideCount) {
            appendLine("""    <p:sldId id="${255 + i}" r:id="rId${i + 1}"/>""")
        }
        appendLine("""  </p:sldIdLst>""")
        appendLine("""  <p:sldSz cx="12192000" cy="6858000"/>""")
        appendLine("""  <p:notesSz cx="6858000" cy="9144000"/>""")
        appendLine("""</p:presentation>""")
    }

    private fun presentationRelsXml(slideCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        appendLine("""  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
        for (i in 1..slideCount) {
            appendLine("""  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
        }
        appendLine("""  <Relationship Id="rId${slideCount + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
        appendLine("""</Relationships>""")
    }

    private fun slideRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
        </Relationships>
    """.trimIndent()

    private fun slideMasterXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
          <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
          <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
          <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
        </p:sldMaster>
    """.trimIndent()

    private fun slideMasterRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
          <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
        </Relationships>
    """.trimIndent()

    private fun slideLayoutXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
          <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
        </p:sldLayout>
    """.trimIndent()

    private fun slideLayoutRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
        </Relationships>
    """.trimIndent()

    private fun themeXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="VideoMindTheme">
          <a:themeElements>
            <a:clrScheme name="VideoMind">
              <a:dk1><a:srgbClr val="0B1630"/></a:dk1>
              <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
              <a:dk2><a:srgbClr val="1E293B"/></a:dk2>
              <a:lt2><a:srgbClr val="F1F5F9"/></a:lt2>
              <a:accent1><a:srgbClr val="2563EB"/></a:accent1>
              <a:accent2><a:srgbClr val="7C3AED"/></a:accent2>
              <a:accent3><a:srgbClr val="38BDF8"/></a:accent3>
              <a:accent4><a:srgbClr val="10B981"/></a:accent4>
              <a:accent5><a:srgbClr val="F59E0B"/></a:accent5>
              <a:accent6><a:srgbClr val="64748B"/></a:accent6>
              <a:hlink><a:srgbClr val="2563EB"/></a:hlink>
              <a:folHlink><a:srgbClr val="7C3AED"/></a:folHlink>
            </a:clrScheme>
            <a:fontScheme name="VideoMindFonts">
              <a:majorFont><a:latin typeface="Calibri"/></a:majorFont>
              <a:minorFont><a:latin typeface="Calibri"/></a:minorFont>
            </a:fontScheme>
            <a:fmtScheme name="Simple"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>
          </a:themeElements>
        </a:theme>
    """.trimIndent()

    private fun slideXml(slide: PresentationSlide, palette: ThemePalette): String {
        val bulletsXml = slide.bulletPoints.joinToString("") { bullet ->
            """
            <a:p>
              <a:r><a:rPr lang="pt-PT" sz="1800"><a:solidFill><a:srgbClr val="${palette.bodyHex}"/></a:solidFill></a:rPr><a:t>• ${esc(bullet)}</a:t></a:r>
            </a:p>
            """.trimIndent()
        }
        val extraCallout = listOfNotNull(
            slide.formulaOrHighlight.takeIf { it.isNotBlank() }?.let { "Destaque / Fórmula: $it" },
            slide.diagramSuggestion.takeIf { it.isNotBlank() }?.let { "Diagrama sugerido: $it" }
        ).joinToString("  |  ")

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:cSld>
                <p:bg><p:bgPr><a:solidFill><a:srgbClr val="${palette.bgHex}"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
                <p:spTree>
                  <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                  <p:grpSpPr/>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="2" name="SectionBadge"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="685800" y="381000"/><a:ext cx="10820400" cy="400000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                    <p:txBody><a:bodyPr/><a:lstStyle/>
                      <a:p><a:r><a:rPr lang="pt-PT" sz="1200" b="1"><a:solidFill><a:srgbClr val="${palette.accentHex}"/></a:solidFill></a:rPr><a:t>VIDEOMIND IA  ·  ${esc(slide.sectionType.uppercase())}  ·  SLIDE ${slide.slideNumber}</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="3" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="685800" y="820000"/><a:ext cx="10820400" cy="900000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                    <p:txBody><a:bodyPr/><a:lstStyle/>
                      <a:p><a:r><a:rPr lang="pt-PT" sz="3000" b="1"><a:solidFill><a:srgbClr val="${palette.titleHex}"/></a:solidFill></a:rPr><a:t>${esc(slide.title)}</a:t></a:r></a:p>
                      <a:p><a:r><a:rPr lang="pt-PT" sz="1600"><a:solidFill><a:srgbClr val="${palette.accentHex}"/></a:solidFill></a:rPr><a:t>${esc(slide.subtitle)}</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="4" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="685800" y="1900000"/><a:ext cx="10820400" cy="3600000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                    <p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>
                      $bulletsXml
                    </p:txBody>
                  </p:sp>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="5" name="FooterCallout"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="685800" y="5750000"/><a:ext cx="10820400" cy="700000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                    <p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>
                      <a:p><a:r><a:rPr lang="pt-PT" sz="1200" i="1"><a:solidFill><a:srgbClr val="${palette.accentHex}"/></a:solidFill></a:rPr><a:t>${esc(extraCallout)}</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent()
    }
}
