package off.kys.backtalk.util

import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeTextParserTest {

    private fun clickableLinks(text: String): List<Pair<String, String>> {
        val annotated = ComposeTextParser.toAnnotatedString(text)
        assertEquals(text, annotated.text)
        return annotated.getLinkAnnotations(0, annotated.length).map { range ->
            val link = range.item
            assertTrue("Expected a clickable link at ${range.start}", link is LinkAnnotation.Clickable)
            val clickable = link as LinkAnnotation.Clickable
            annotated.text.substring(range.start, range.end) to clickable.tag
        }
    }

    @Test
    fun `turkish mention is parsed as a clickable link`() {
        val links = clickableLinks("Merhaba @ömer nasılsın?")

        assertEquals(listOf("@ömer" to "ömer"), links)
    }

    @Test
    fun `multiple unicode mentions are parsed in order`() {
        val links = clickableLinks("@ömer ve @Işıl_2 konuştu")

        assertEquals(
            listOf("@ömer" to "ömer", "@Işıl_2" to "Işıl_2"),
            links
        )
    }

    @Test
    fun `turkish hashtag is parsed as a clickable link`() {
        val links = clickableLinks("Bugün #günlük yazdım")

        assertEquals(listOf("#günlük" to "hashtag:günlük"), links)
    }

    @Test
    fun `unicode hashtag with digits and underscore is parsed`() {
        val links = clickableLinks("Notlar #ağaç_2 ve #çalışma")

        assertEquals(
            listOf(
                "#ağaç_2" to "hashtag:ağaç_2",
                "#çalışma" to "hashtag:çalışma"
            ),
            links
        )
    }

    @Test
    fun `mention and hashtag in one text are both parsed`() {
        val links = clickableLinks("@ömer #günlük")

        assertEquals(
            listOf(
                "@ömer" to "ömer",
                "#günlük" to "hashtag:günlük"
            ),
            links
        )
    }
}
