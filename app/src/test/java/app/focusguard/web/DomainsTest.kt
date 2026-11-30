package app.focusguard.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainsTest {

    @Test
    fun `reads the host from address bar texts`() {
        assertEquals("instagram.com", Domains.hostOf("instagram.com"))
        assertEquals("instagram.com", Domains.hostOf("instagram.com/explore/"))
        assertEquals("m.youtube.com", Domains.hostOf("https://m.youtube.com/watch?v=1"))
        assertEquals("instagram.com", Domains.hostOf("https://www.instagram.com"))
        assertEquals("example.com", Domains.hostOf("HTTP://Example.com:8080/a#b"))
    }

    @Test
    fun `ignores what is not a web address`() {
        assertNull(Domains.hostOf(""))
        assertNull(Domains.hostOf("funny cats"))
        assertNull(Domains.hostOf("cats"))
        assertNull(Domains.hostOf("chrome://newtab"))
        assertNull(Domains.hostOf("about:blank"))
        assertNull(Domains.hostOf("Search or type web address"))
    }

    @Test
    fun `normalizes user input and blocklist entries`() {
        assertEquals("instagram.com", Domains.normalize("*.instagram.com"))
        assertEquals("instagram.com", Domains.normalize(" https://www.instagram.com/ "))
        assertNull(Domains.normalize("not a site"))
    }

    @Test
    fun `parents go up to the registrable part`() {
        assertEquals(listOf("a.b.example.com", "b.example.com", "example.com"), Domains.parents("a.b.example.com"))
        assertEquals(listOf("example.com"), Domains.parents("example.com"))
    }

    @Test
    fun `parses hosts and plain blocklist lines`() {
        assertEquals("example.com", Domains.parseBlocklistLine("0.0.0.0 example.com"))
        assertEquals("example.com", Domains.parseBlocklistLine("127.0.0.1\twww.example.com # tracker"))
        assertEquals("example.com", Domains.parseBlocklistLine("example.com"))
        assertNull(Domains.parseBlocklistLine("# comment"))
        assertNull(Domains.parseBlocklistLine(""))
        assertNull(Domains.parseBlocklistLine("0.0.0.0 0.0.0.0"))
        assertNull(Domains.parseBlocklistLine("127.0.0.1 localhost"))
    }

    @Test
    fun `a domain covers its subdomains only`() {
        assertTrue(Domains.matches("instagram.com", "instagram.com"))
        assertTrue(Domains.matches("m.instagram.com", "instagram.com"))
        assertFalse(Domains.matches("notinstagram.com", "instagram.com"))
        assertFalse(Domains.matches("instagram.com.evil.io", "instagram.com"))
    }
}
