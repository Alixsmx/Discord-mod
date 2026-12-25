package pl.fhweb.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class ToUrlTest {
    private fun check(input: String, expected: String) =
        assertEquals(expected, toUrl(input, Engine.DuckDuckGo))

    private fun search(input: String, encoded: String) = check(input, "https://duckduckgo.com/?q=$encoded")

    @Test
    fun addresses() {
        check("example.com", "https://example.com")
        check("  www.onet.pl/a?b=1#c ", "https://www.onet.pl/a?b=1#c")
        check("http://example.com", "http://example.com")
        check("HTTPS://Example.com/x", "HTTPS://Example.com/x")
        check("żółw.pl", "https://żółw.pl")
        check("example.com:8080/x", "https://example.com:8080/x")
        check("localhost:3000", "http://localhost:3000")
        check("192.168.1.1", "http://192.168.1.1")
    }

    @Test
    fun phrases() {
        search("pogoda warszawa", "pogoda+warszawa")
        search("kotlin", "kotlin")
        search("3.14", "3.14")
        search("c++ & java", "c%2B%2B+%26+java")
        search("co to jest example.com", "co+to+jest+example.com")
        search("javascript:alert(1)", "javascript%3Aalert%281%29")
        search("file:///sdcard", "file%3A%2F%2F%2Fsdcard")
    }

    @Test
    fun pretty() = assertEquals("example.com", prettyUrl("https://www.example.com/a/b?c"))
}
