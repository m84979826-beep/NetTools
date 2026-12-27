package com.example

import com.example.model.DnsCatalog
import com.example.network.DnsPacketCodec
import com.example.network.NetworkToolsEngine
import com.example.network.NetworkToolsEngine.Companion.DataUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class NetToolsUnitTest {

    @Test
    fun dnsCatalogContainsAllSixRequiredProviders() {
        val names = DnsCatalog.providers.map { it.name }.toSet()
        assertEquals(6, DnsCatalog.providers.size)
        assertTrue(names.contains("Cloudflare"))
        assertTrue(names.contains("Google Public DNS"))
        assertTrue(names.contains("Quad9"))
        assertTrue(names.contains("AdGuard DNS"))
        assertTrue(names.contains("OpenDNS"))
        assertTrue(names.contains("Control D"))
    }

    @Test
    fun dnsQueryBuilderCreatesValidHeaderAndDomainLabels() {
        val query = DnsPacketCodec.buildDnsQuery("example.com", transactionId = 0x1234)
        assertEquals(0x12.toByte(), query[0])
        assertEquals(0x34.toByte(), query[1])
        assertEquals(0x01.toByte(), query[2]) // RD flag
        assertEquals(0x00.toByte(), query[4])
        assertEquals(0x01.toByte(), query[5]) // QDCOUNT = 1
        assertEquals(7.toByte(), query[12]) // "example".length
    }

    @Test
    fun ipv4UdpDnsPacketRoundTripParsesAndBuildsResponse() {
        val dnsPayload = DnsPacketCodec.buildDnsQuery("example.com", 0xABCD)
        val totalLen = 20 + 8 + dnsPayload.size
        val raw = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(raw)

        // IPv4 header
        buf.put(0x45.toByte())
        buf.put(0.toByte())
        buf.putShort(totalLen.toShort())
        buf.putShort(0.toShort())
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(17.toByte()) // UDP
        buf.putShort(0.toShort())
        buf.put(byteArrayOf(10, 233.toByte(), 233.toByte(), 1))
        buf.put(byteArrayOf(10, 233.toByte(), 233.toByte(), 2))

        // UDP header
        buf.putShort(51234.toShort())
        buf.putShort(53.toShort())
        buf.putShort((8 + dnsPayload.size).toShort())
        buf.putShort(0.toShort())
        buf.put(dnsPayload)

        val parsed = DnsPacketCodec.parseUdpDnsPacket(raw, raw.size)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.ipVersion)
        assertEquals(53, parsed.destinationPort)
        assertEquals(51234, parsed.sourcePort)

        val responsePacket = DnsPacketCodec.buildUdpResponsePacket(parsed, dnsPayload)
        assertEquals(totalLen, responsePacket.size)
        // Source IP should now be 10.233.233.2 and dst port 51234
        assertEquals(2.toByte(), responsePacket[15])
        assertEquals(1.toByte(), responsePacket[19])
        assertEquals(53, ((responsePacket[20].toInt() and 0xFF) shl 8) or (responsePacket[21].toInt() and 0xFF))
    }

    @Test
    fun passwordGeneratorRespectsLengthAndEntropy() {
        val (pwd, entropy) = NetworkToolsEngine.generateSecurePassword(
            length = 20,
            includeUpper = true,
            includeLower = true,
            includeDigits = true,
            includeSymbols = true,
            excludeAmbiguous = true
        )
        assertEquals(20, pwd.length)
        assertTrue(entropy > 80.0)
    }

    @Test
    fun dataSizeConverterHandlesBinaryAndDecimalBases() {
        val binary = NetworkToolsEngine.convertDataSize(1.0, DataUnit.GB, useBinary = true)
        assertEquals(1024.0, binary[DataUnit.MB]!!, 0.0001)
        assertEquals(1024.0 * 1024.0, binary[DataUnit.KB]!!, 0.001)

        val decimal = NetworkToolsEngine.convertDataSize(1.0, DataUnit.GB, useBinary = false)
        assertEquals(1000.0, decimal[DataUnit.MB]!!, 0.0001)
        assertEquals(0.001, decimal[DataUnit.TB]!!, 0.00001)
    }
}
