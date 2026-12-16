package com.droid.dolphy

import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import java.util.PriorityQueue
import kotlin.math.roundToInt

/**
 * Wire encoders for the supported USB IR dongles.
 *
 * They live in their own file so the pure byte-level logic can be tested on the
 * JVM without a USB device attached.
 */

/**
 * Picks which endpoint numbers to use on an interface.
 *
 * Bulk IN/OUT endpoints usually share a number (0x01 / 0x81) but some dongles
 * use different numbers (for example OUT 0x02, IN 0x81). Prefer a matching
 * pair, otherwise fall back to the first OUT and the first IN.
 */
internal fun chooseEndpointPairNumbers(outNumbers: List<Int>, inNumbers: List<Int>): Pair<Int, Int>? {
    if (outNumbers.isEmpty() || inNumbers.isEmpty()) return null
    val inSet = inNumbers.toSet()
    val shared = outNumbers.filter { it in inSet }.minOrNull()
    if (shared != null) return shared to shared
    return outNumbers.min() to inNumbers.min()
}

internal fun drainUsb(conn: UsbDeviceConnection?, inEp: UsbEndpoint?, timeoutMs: Int) {
    if (conn == null || inEp == null) return
    val size = maxOf(64, inEp.maxPacketSize)
    val buf = ByteArray(size)
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        val res = conn.bulkTransfer(inEp, buf, size, 15)
        if (res <= 0) break
    }
}

/**
 * ZaZa / Tiqiaa / Tview dongles (VID 0x10C4 or 0x045E, PID 0x8468).
 * "ST" framed protocol: a hello frame opens the session, then RLE mark/space
 * payloads are sent in chunks.
 */
internal class LegacyBulkStEncoder {
    private var e = 1
    private var f = 0

    private fun nextE(): Int {
        e = if (e < 0x0F) e + 1 else 0x01
        return e
    }

    private fun nextF(): Int {
        f = if (f < 0x7F) f + 1 else 0x01
        return f
    }

    fun openHandshake(conn: UsbDeviceConnection, inEp: UsbEndpoint, outEp: UsbEndpoint): Boolean {
        drainUsb(conn, inEp, 80)
        val frame = byteArrayOf(
            0x02, 0x09, nextE().toByte(), 0x01, 0x01, 0x53, 0x54, nextF().toByte(), 0x53, 0x45, 0x4E
        )
        val sent = conn.bulkTransfer(outEp, frame, frame.size, 250)
        drainUsb(conn, inEp, 250)
        return sent > 0
    }

    fun postTransmitDelayMs(pattern: IntArray): Int {
        var totalUs = 0
        for (v in pattern) totalUs += maxOf(0, v)
        return maxOf(25, (totalUs / 1000) + 2)
    }

    fun encode(freqHz: Int, pattern: IntArray): List<ByteArray>? {
        if (pattern.isEmpty()) return null
        val normalized = pattern.map { maxOf(1, it) }.toMutableList()
        if (normalized.size % 2 == 0) {
            val tail = normalized.last()
            normalized[normalized.size - 1] = if (tail > 3000) tail - 3000 else 10
        }

        val payload = mutableListOf<Byte>(0x53, 0x54, nextF().toByte(), 0x44, 0x00)
        for (i in normalized.indices) {
            var units = normalized[i] / 16
            if (units <= 0) units = 1
            val isMark = (i % 2 == 0)
            while (units > 0) {
                val chunk = minOf(units, 0x7F)
                units -= chunk
                val byteVal = chunk or (if (isMark) 0x80 else 0x00)
                payload.add(byteVal.toByte())
            }
        }
        payload.add(0x45.toByte())
        payload.add(0x4E.toByte())

        val maxPayloadPerFrame = 0x38
        val total = maxOf(1, (payload.size + maxPayloadPerFrame - 1) / maxPayloadPerFrame)
        val eVal = nextE().toByte()
        val frames = mutableListOf<ByteArray>()
        var offset = 0
        var index = 1
        while (offset < payload.size) {
            val take = minOf(maxPayloadPerFrame, payload.size - offset)
            val frame = ByteArray(take + 5)
            frame[0] = 0x02
            frame[1] = (take + 3).toByte()
            frame[2] = eVal
            frame[3] = total.toByte()
            frame[4] = index.toByte()
            for (j in 0 until take) {
                frame[5 + j] = payload[offset + j]
            }
            frames.add(frame)
            offset += take
            index++
        }
        return frames
    }
}

/**
 * ElkSmart / Ocrustar D552 and D226 dongles (VID 0x045C).
 * The byte layout follows the reverse-engineered protocol: hello + device ID
 * handshake, pulse-pair compression, optional Huffman coding for D226, then
 * 62-byte frames with a mangled checksum.
 */
internal class ElkSmartBulkEncoder {
    var subtype: String? = null
        private set

    fun openHandshake(conn: UsbDeviceConnection, inEp: UsbEndpoint, outEp: UsbEndpoint): Boolean {
        drainUsb(conn, inEp, 80)
        val identify = byteArrayOf(0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte())
        val size = maxOf(64, inEp.maxPacketSize)

        var deviceId: Pair<Int, Int>? = null
        for (attempt in 0 until 3) {
            if (conn.bulkTransfer(outEp, identify, identify.size, 200) <= 0) continue
            val resp = ByteArray(size)
            val n = conn.bulkTransfer(inEp, resp, size, 450)
            if (n >= 6) {
                val p0 = resp[0].toInt() and 0xFF
                val p1 = resp[1].toInt() and 0xFF
                val p2 = resp[2].toInt() and 0xFF
                val p3 = resp[3].toInt() and 0xFF
                if (p0 == 0xFC && p1 == 0xFC && p2 == 0xFC && p3 == 0xFC) {
                    deviceId = (resp[4].toInt() and 0xFF) to (resp[5].toInt() and 0xFF)
                    break
                }
            }
        }
        val id = deviceId ?: return false
        subtype = when (id) {
            0x70 to 0x01 -> "D552"
            0x02 to 0xAA -> "D226"
            else -> "D552"
        }
        // Protocol requires an AUTH_ACK after the device identifies itself.
        val ack = byteArrayOf(0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte())
        return conn.bulkTransfer(outEp, ack, ack.size, 200) > 0
    }

    fun postTransmitDelayMs(pattern: IntArray): Int {
        var totalUs = 0
        for (v in pattern) totalUs += maxOf(0, v)
        return maxOf(80, ((totalUs + 500) / 1000) + 25)
    }

    fun encode(freqHz: Int, pattern: IntArray): List<ByteArray>? {
        if (pattern.isEmpty()) return null
        val pulses = mutableListOf<Pair<Int, Int>>()
        var idx = 0
        while (idx < pattern.size) {
            val onUs = maxOf(0, pattern[idx])
            val offUs = if (idx + 1 < pattern.size) maxOf(0, pattern[idx + 1]) else 10000
            pulses.add(Pair(onUs, offUs))
            idx += 2
        }

        val raw = compressPulses(pulses)
        val payload = if (subtype == "D226") encodeD226Payload(raw) else raw

        val f = freqHz + 0x7FFFF
        val msg = mutableListOf<Byte>()
        msg.add(0xFF.toByte()); msg.add(0xFF.toByte()); msg.add(0xFF.toByte()); msg.add(0xFF.toByte())
        msg.add(mangleByte(f shr 8))
        msg.add(mangleByte(f shr 16))
        msg.add(mangleByte(f))
        msg.add(mangleByte(payload.size shr 8))
        msg.add(mangleByte(payload.size))
        for (b in payload) msg.add(b)

        val frames = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < msg.size) {
            val chunk = minOf(62, msg.size - offset)
            val frame = ByteArray(if (chunk == 62) 63 else chunk)
            for (j in 0 until chunk) {
                frame[j] = msg[offset + j]
            }
            if (chunk == 62) {
                frame[62] = checksum62(frame)
            }
            frames.add(frame)
            offset += chunk
        }
        return frames
    }

    /**
     * Encodes the top-2 pulse-pair dictionary.
     *
     * The device expects the shorter pair as pair0 (shorthand 0x00) and the
     * longer pair as pair1 (shorthand 0x01), with pair1 written first in the
     * header. Picking the top 2 by frequency and then ordering them by total
     * duration keeps that layout.
     */
    internal fun compressPulses(pulses: List<Pair<Int, Int>>): ByteArray {
        if (pulses.isEmpty()) return ByteArray(0)
        val freq = mutableMapOf<Pair<Int, Int>, Int>()
        for (p in pulses) freq[p] = (freq[p] ?: 0) + 1
        val top = freq.entries.sortedByDescending { it.value }.take(2).map { it.key }
        val byDuration = top.sortedBy { it.first + it.second }
        val pair0 = byDuration[0]
        val pair1 = byDuration.getOrElse(1) { byDuration[0] }

        val out = mutableListOf<Byte>()
        compressValueUs(pair1.first, out)
        compressValueUs(pair1.second, out)
        compressValueUs(pair0.first, out)
        compressValueUs(pair0.second, out)
        out.add(0xFF.toByte()); out.add(0xFF.toByte()); out.add(0xFF.toByte())

        for (p in pulses) {
            if (p == pair0) {
                out.add(0x00.toByte())
            } else if (p == pair1) {
                out.add(0x01.toByte())
            } else {
                compressValueUs(p.first, out)
                compressValueUs(p.second, out)
            }
        }
        return out.toByteArray()
    }

    /**
     * LEB128 with the protocol's divide-by-16 prescaling. For example
     * 9000 us -> 563 -> B3 04 and 40000 us -> 2500 -> C4 13.
     * Values <= 1 are emitted as-is.
     */
    internal fun compressValueUs(valueUs: Int, out: MutableList<Byte>) {
        var v = if (valueUs <= 1) valueUs else (valueUs / 16.0f).roundToInt()
        while (true) {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            if ((b and 0xFF) == 0xFF) b = 0xFE
            out.add((b and 0xFF).toByte())
            if (v == 0) break
        }
    }

    internal fun encodeD226Payload(raw: ByteArray): ByteArray {
        if (raw.isEmpty()) return raw
        val freq = IntArray(256)
        for (b in raw) freq[b.toInt() and 0xFF]++

        class Node(val symbol: Int?, val weight: Int, val left: Node? = null, val right: Node? = null) : Comparable<Node> {
            override fun compareTo(other: Node): Int = this.weight.compareTo(other.weight)
        }

        val pq = PriorityQueue<Node>()
        for (i in 0 until 256) {
            if (freq[i] > 0) pq.add(Node(i, freq[i]))
        }
        if (pq.isEmpty()) return raw
        while (pq.size > 1) {
            val left = pq.poll()!!
            val right = pq.poll()!!
            pq.add(Node(null, left.weight + right.weight, left, right))
        }

        val codeMap = mutableMapOf<Int, String>()
        fun buildCodes(n: Node, prefix: String) {
            if (n.symbol != null) {
                codeMap[n.symbol] = if (prefix.isEmpty()) "0" else prefix
                return
            }
            n.left?.let { buildCodes(it, prefix + "0") }
            n.right?.let { buildCodes(it, prefix + "1") }
        }
        buildCodes(pq.peek()!!, "")

        val out = mutableListOf<Byte>()
        val numCodes = codeMap.size
        out.add(((numCodes shr 8) and 0xFF).toByte())
        out.add((numCodes and 0xFF).toByte())
        for ((sym, _) in codeMap.entries.sortedBy { it.key }) {
            val w = freq[sym]
            out.add((sym and 0xFF).toByte())
            out.add(((w shr 8) and 0xFF).toByte())
            out.add((w and 0xFF).toByte())
        }

        val bitStr = StringBuilder()
        for (b in raw) {
            bitStr.append(codeMap[b.toInt() and 0xFF] ?: "0")
        }
        val tailBits = bitStr.length % 8
        if (tailBits > 0) {
            for (k in 0 until (8 - tailBits)) bitStr.append("0")
        }
        out.add((tailBits and 0xFF).toByte())
        var idx = 0
        while (idx < bitStr.length) {
            val b = bitStr.substring(idx, idx + 8).toInt(2)
            out.add((b and 0xFF).toByte())
            idx += 8
        }
        return out.toByteArray()
    }

    internal fun mangleByte(v: Int): Byte {
        var value = v and 0xFF
        var reversed = 0
        for (i in 0 until 8) {
            reversed = (reversed shl 1) or (value and 1)
            value = value shr 1
        }
        return (reversed.inv() and 0xFF).toByte()
    }

    internal fun checksum62(buf: ByteArray): Byte {
        var total = 0
        for (i in 0 until 62) {
            total += buf[i].toInt() and 0xFF
        }
        val x = (total and 0xF0) or ((total shr 8) and 0x0F)
        return mangleByte(x)
    }
}
