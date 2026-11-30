package com.infinity.daymark.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontmatterTest {

    private fun entry(
        body: String = "",
        ai: String = "",
        title: String = "",
        mood: String = ""
    ) = DiaryEntry(
        id = "fixed-id",
        title = title,
        mood = mood,
        body = body,
        createdAt = 1_795_960_187_602L,
        createdLocal = "2026-11-29T21:49:47.602+08:00",
        updatedAt = 1_795_960_187_602L,
        aiSummary = ai
    )

    @Test
    fun roundTripWithoutAiKeepsBodyExactly() {
        val body = "第一行\n\n第三行\n"
        val parsed = Frontmatter.parse(Frontmatter.serialize(entry(body = body)))
        assertEquals(body, parsed.body)
    }

    @Test
    fun roundTripWithAiKeepsBodyExactly() {
        val body = "第一行\n\n第三行"
        val parsed = Frontmatter.parse(
            Frontmatter.serialize(entry(body = body, ai = "一句话摘要：写了点东西"))
        )
        assertEquals(body, parsed.body)
        assertEquals("一句话摘要：写了点东西", parsed.aiSummary)
    }

    @Test
    fun repeatedSavesDoNotGrowBody() {
        var text = Frontmatter.serialize(entry(body = "只有一行", ai = "摘要"))
        repeat(5) {
            val parsed = Frontmatter.parse(text)
            text = Frontmatter.serialize(parsed.copy(updatedAt = parsed.updatedAt + 1))
        }
        assertEquals("只有一行", Frontmatter.parse(text).body)
    }

    @Test
    fun emptyBodyWithAiStaysEmpty() {
        val parsed = Frontmatter.parse(
            Frontmatter.serialize(entry(body = "", ai = "只有摘要"))
        )
        assertEquals("", parsed.body)
    }

    @Test
    fun parseNormalizesBomAndCrlf() {
        val raw = "\uFEFF---\r\nid: x\r\ncreated_at: 1\r\n---\r\n第一行\r\n第二行"
        val parsed = Frontmatter.parse(raw)
        assertEquals("x", parsed.id)
        assertEquals("第一行\n第二行", parsed.body)
    }

    @Test
    fun missingFrontmatterIsTreatedAsPlainBody() {
        val parsed = Frontmatter.parse("就是一段普通文本", fallbackId = "fallback")
        assertEquals("fallback", parsed.id)
        assertEquals("就是一段普通文本", parsed.body)
    }

    @Test
    fun aiSectionSurvivesWhenBodyContainsTheMarkerWord() {
        val body = "今天提到了 AI_SUMMARY 这个词但没有注释边界"
        val parsed = Frontmatter.parse(
            Frontmatter.serialize(entry(body = body, ai = "摘要"))
        )
        assertEquals(body, parsed.body)
        assertEquals("摘要", parsed.aiSummary)
    }

    @Test
    fun serializeHasNoCrlf() {
        val text = Frontmatter.serialize(entry(body = "一\n二", ai = "摘要"))
        assertFalse(text.contains("\r\n"))
        assertTrue(text.startsWith("---\n"))
    }
}
