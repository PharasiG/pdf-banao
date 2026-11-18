package io.github.zav.pdfbanao.feature.settings.licenses

import org.junit.Assert.assertEquals
import org.junit.Test

/** License texts as paragraphs that fill a phone's screen (decision 032). */
class ReflowTest {
    @Test
    fun linesOfAParagraphAreJoinedAndEmptyLinesStillSeparateParagraphs() {
        val text = "                                 Apache License\n" +
            "                           Version 2.0, January 2004\n" +
            "\n" +
            "   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION\n" +
            "\n" +
            "   1. Definitions.\n" +
            "\n\n" +
            "      \"License\" shall mean the terms and conditions for use,\n" +
            "      reproduction, and distribution.\r\n"

        assertEquals(
            "Apache License Version 2.0, January 2004\n\n" +
                "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION\n\n" +
                "1. Definitions.\n\n" +
                "\"License\" shall mean the terms and conditions for use, reproduction, and distribution.",
            reflow(text),
        )
    }

    @Test
    fun aShortTextStaysAsItIs() {
        assertEquals("Permission is hereby granted.", reflow("Permission is hereby granted."))
    }
}
