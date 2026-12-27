package com.example.network

import java.nio.ByteBuffer

/**
 * Minimal, pure-Kotlin IPv4/IPv6 + UDP packet codec for local DNS VPN forwarding.
 * Handles parsing incoming UDP/53 packets from Android's TUN descriptor and
 * crafting valid checksummed UDP responses back to the originating app.
 */
object DnsPacketCodec {

    data class ParsedUdpDnsPacket(
        val ipVersion: Int,
        val sourceIp: ByteArray,
        val destinationIp: ByteArray,
        val sourcePort: Int,
        val destinationPort: Int,
        val dnsPayload: ByteArray
    )

    fun parseUdpDnsPacket(buffer: ByteArray, length: Int): ParsedUdpDnsPacket? {
        if (length < 28) return null
        val version = (buffer[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> parseIpv4Udp(buffer, length)
            6 -> parseIpv6Udp(buffer, length)
            else -> null
        }
    }

    private fun parseIpv4Udp(buffer: ByteArray, length: Int): ParsedUdpDnsPacket? {
        val ihl = (buffer[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null
        val protocol = buffer[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val srcPort = readUInt16(buffer, ihl)
        val dstPort = readUInt16(buffer, ihl + 2)
        if (dstPort != 53) return null // DNS port only

        val udpLength = readUInt16(buffer, ihl + 4)
        val payloadLength = udpLength - 8
        val payloadStart = ihl + 8
        if (payloadLength <= 0 || payloadStart + payloadLength > length) return null

        val srcIp = buffer.copyOfRange(12, 16)
        val dstIp = buffer.copyOfRange(16, 20)
        val payload = buffer.copyOfRange(payloadStart, payloadStart + payloadLength)
        return ParsedUdpDnsPacket(4, srcIp, dstIp, srcPort, dstPort, payload)
    }

    private fun parseIpv6Udp(buffer: ByteArray, length: Int): ParsedUdpDnsPacket? {
        if (length < 48) return null
        val nextHeader = buffer[6].toInt() and 0xFF
        if (nextHeader != 17) return null // UDP only

        val srcPort = readUInt16(buffer, 40)
        val dstPort = readUInt16(buffer, 42)
        if (dstPort != 53) return null

        val udpLength = readUInt16(buffer, 44)
        val payloadLength = udpLength - 8
        val payloadStart = 48
        if (payloadLength <= 0 || payloadStart + payloadLength > length) return null

        val srcIp = buffer.copyOfRange(8, 24)
        val dstIp = buffer.copyOfRange(24, 40)
        val payload = buffer.copyOfRange(payloadStart, payloadStart + payloadLength)
        return ParsedUdpDnsPacket(6, srcIp, dstIp, srcPort, dstPort, payload)
    }

    fun buildUdpResponsePacket(request: ParsedUdpDnsPacket, dnsResponse: ByteArray): ByteArray {
        return when (request.ipVersion) {
            4 -> buildIpv4UdpResponse(request, dnsResponse)
            6 -> buildIpv6UdpResponse(request, dnsResponse)
            else -> throw IllegalArgumentException("Unsupported IP version: ${request.ipVersion}")
        }
    }

    private fun buildIpv4UdpResponse(request: ParsedUdpDnsPacket, payload: ByteArray): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + payload.size
        val totalLen = ipHeaderLen + udpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // IPv4 header
        buf.put(0x45.toByte()) // Version 4, IHL 5
        buf.put(0x00.toByte()) // DSCP/ECN
        buf.putShort(totalLen.toShort())
        buf.putShort(0.toShort()) // Identification
        buf.putShort(0x4000.toShort()) // Don't Fragment
        buf.put(64.toByte()) // TTL
        buf.put(17.toByte()) // Protocol UDP
        buf.putShort(0.toShort()) // Header checksum placeholder
        buf.put(request.destinationIp) // Swap src/dst
        buf.put(request.sourceIp)

        val ipChecksum = computeIpv4Checksum(packet, 0, ipHeaderLen)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // UDP header
        buf.putShort(request.destinationPort.toShort()) // src port 53
        buf.putShort(request.sourcePort.toShort()) // dst port
        buf.putShort(udpLen.toShort())
        buf.putShort(0.toShort()) // UDP checksum (optional for IPv4; 0 is valid)
        buf.put(payload)

        return packet
    }

    private fun buildIpv6UdpResponse(request: ParsedUdpDnsPacket, payload: ByteArray): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 40 + udpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // IPv6 header
        buf.putInt(0x60000000) // Version 6
        buf.putShort(udpLen.toShort())
        buf.put(17.toByte()) // Next header: UDP
        buf.put(64.toByte()) // Hop limit
        buf.put(request.destinationIp) // Swap src/dst
        buf.put(request.sourceIp)

        // UDP header
        buf.putShort(request.destinationPort.toShort())
        buf.putShort(request.sourcePort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0.toShort()) // checksum placeholder
        buf.put(payload)

        val udpChecksum = computeIpv6UdpChecksum(
            srcIp = request.destinationIp,
            dstIp = request.sourceIp,
            udpSegment = packet,
            udpOffset = 40,
            udpLen = udpLen
        )
        val finalChecksum = if (udpChecksum == 0) 0xFFFF else udpChecksum
        packet[46] = ((finalChecksum ushr 8) and 0xFF).toByte()
        packet[47] = (finalChecksum and 0xFF).toByte()

        return packet
    }

    /**
     * Crafts a minimal standard DNS query packet (UDP payload) for an A record lookup.
     * Used by the real DNS response-time tester and DNS checker.
     */
    fun buildDnsQuery(domain: String, transactionId: Int, queryType: Int = 1): ByteArray {
        val labels = domain.trim().trimEnd('.').split('.').filter { it.isNotEmpty() }
        val qnameSize = labels.sumOf { it.length + 1 } + 1
        val packet = ByteArray(12 + qnameSize + 4)
        val buf = ByteBuffer.wrap(packet)

        buf.putShort(transactionId.toShort())
        buf.putShort(0x0100.toShort()) // Standard query with recursion desired
        buf.putShort(1.toShort()) // QDCOUNT
        buf.putShort(0.toShort()) // ANCOUNT
        buf.putShort(0.toShort()) // NSCOUNT
        buf.putShort(0.toShort()) // ARCOUNT

        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            buf.put(bytes.size.toByte())
            buf.put(bytes)
        }
        buf.put(0.toByte()) // Root terminator
        buf.putShort(queryType.toShort()) // QTYPE (1=A, 28=AAAA)
        buf.putShort(1.toShort()) // QCLASS (IN)
        return packet
    }

    /**
     * Extracts IPv4 (A) and IPv6 (AAAA) answer strings from a raw DNS response packet.
     */
    fun parseDnsAnswerIps(response: ByteArray, length: Int): List<String> {
        if (length < 12) return emptyList()
        val qdCount = readUInt16(response, 4)
        val anCount = readUInt16(response, 6)
        var offset = 12

        // Skip questions
        repeat(qdCount) {
            offset = skipDnsName(response, offset, length)
            if (offset < 0 || offset + 4 > length) return emptyList()
            offset += 4
        }

        val results = mutableListOf<String>()
        repeat(anCount) {
            offset = skipDnsName(response, offset, length)
            if (offset < 0 || offset + 10 > length) return results
            val type = readUInt16(response, offset)
            val dataLen = readUInt16(response, offset + 8)
            offset += 10
            if (offset + dataLen > length) return results
            if (type == 1 && dataLen == 4) {
                val ip = "${response[offset].toInt() and 0xFF}.${response[offset + 1].toInt() and 0xFF}.${response[offset + 2].toInt() and 0xFF}.${response[offset + 3].toInt() and 0xFF}"
                results.add(ip)
            } else if (type == 28 && dataLen == 16) {
                val addr = try {
                    java.net.InetAddress.getByAddress(response.copyOfRange(offset, offset + 16)).hostAddress
                } catch (_: Throwable) {
                    null
                }
                if (addr != null) results.add(addr)
            }
            offset += dataLen
        }
        return results
    }

    private fun skipDnsName(data: ByteArray, startOffset: Int, length: Int): Int {
        var offset = startOffset
        var safety = 0
        while (offset < length && safety++ < 128) {
            val len = data[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if ((len and 0xC0) == 0xC0) {
                return if (offset + 2 <= length) offset + 2 else -1
            }
            offset += len + 1
        }
        return -1
    }

    private fun readUInt16(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun computeIpv4Checksum(data: ByteArray, offset: Int, len: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + len) {
            if (i == offset + 10) {
                i += 2
                continue
            }
            val word = if (i + 1 < offset + len) readUInt16(data, i) else (data[i].toInt() and 0xFF) shl 8
            sum += word
            i += 2
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeIpv6UdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        udpSegment: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        var i = 0
        while (i < 16) {
            sum += readUInt16(srcIp, i)
            sum += readUInt16(dstIp, i)
            i += 2
        }
        sum += udpLen.toLong()
        sum += 17L // Next header UDP

        var j = 0
        while (j < udpLen) {
            if (j == 6) {
                j += 2
                continue
            }
            val word = if (j + 1 < udpLen) {
                readUInt16(udpSegment, udpOffset + j)
            } else {
                (udpSegment[udpOffset + j].toInt() and 0xFF) shl 8
            }
            sum += word
            j += 2
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }
}
