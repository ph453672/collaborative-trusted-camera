package org.ctc.shared.utils

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import kotlin.random.Random

class TlvTest {

    @Test
    fun `writeTlv writes correct header and value`() {
        val buf = mutableListOf<Byte>()
        val value = byteArrayOf(0x01, 0x02)
        buf.writeTlv(tag = 1, value = value)

        val expected = byteArrayOf(
            0x04, 0x02,
            0x01, 0x02
        )
        Assertions.assertArrayEquals(expected, buf.toByteArray())
    }

    @Test
    fun `writeTlv accepts upper tag boundary 63`() {
        val buf = mutableListOf<Byte>()
        buf.writeTlv(63, byteArrayOf())

        Assertions.assertEquals(0xFC.toByte(), buf[0])
        Assertions.assertEquals(0x00.toByte(), buf[1])
    }

    @Test
    fun `writeTlv accepts length boundary 1023`() {
        val buf = mutableListOf<Byte>()
        val big = ByteArray(1023) { it.toByte() }
        buf.writeTlv(0, big)

        Assertions.assertEquals(1025, buf.size)
    }

    @Test
    fun `writeTlv rejects tag 64`() {
        val buf = mutableListOf<Byte>()
        Assertions.assertThrows(IllegalArgumentException::class.java) {
            buf.writeTlv(64, byteArrayOf())
        }
    }

    @Test
    fun `writeTlv rejects length 1024`() {
        val buf = mutableListOf<Byte>()
        val tooBig = ByteArray(1024)
        Assertions.assertThrows(IllegalArgumentException::class.java) {
            buf.writeTlv(0, tooBig)
        }
    }

    @Test
    fun `readTlv returns correct triple`() {
        val tag = 42
        val value = ByteArray(17) { Random.nextInt().toByte() }
        val buf = mutableListOf<Byte>()
        buf.writeTlv(tag, value)
        val byteArray = buf.toByteArray()

        val (parsedTag, nextOffset, parsedValue) = byteArray.readTlv(0)
        Assertions.assertEquals(tag, parsedTag)
        Assertions.assertEquals(byteArray.size, nextOffset)
        Assertions.assertArrayEquals(value, parsedValue)
    }

    @Test
    fun `readTlv detects incomplete header`() {
        val buf = byteArrayOf(0x00)
        Assertions.assertThrows(IllegalStateException::class.java) {
            buf.readTlv(0)
        }
    }

    @Test
    fun `readTlv detects truncated value`() {
        val buf = byteArrayOf(0x00, 0x05, 0x01, 0x02, 0x03)
        Assertions.assertThrows(IllegalStateException::class.java) {
            buf.readTlv(0)
        }
    }
}