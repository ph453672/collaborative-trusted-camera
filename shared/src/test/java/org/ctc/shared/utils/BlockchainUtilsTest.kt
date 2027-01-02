package org.ctc.shared.utils

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.web3j.crypto.Hash
import java.math.BigDecimal
import java.math.BigInteger
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class BlockchainUtilsTest {
    private val mapper = ObjectMapper()
    private val calls = CopyOnWriteArrayList<String>()
    private var stored = ""
    private var status = "0x1"
    private var nodeIsBehind = false
    private lateinit var node: HttpServer

    @BeforeEach
    fun start() {
        node = HttpServer.create(InetSocketAddress("localhost", 18545), 0)
        node.createContext("/") { exchange ->
            val request = mapper.readTree(exchange.requestBody)
            val method = request["method"].asText()
            calls += method
            val answer = mapper.writeValueAsBytes(mapOf("jsonrpc" to "2.0", "id" to request["id"].asLong(), "result" to answer(method, request["params"])))
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        node.start()
    }

    @AfterEach
    fun stop() = node.stop(0)

    private fun answer(method: String, params: JsonNode): Any = when (method) {
        "eth_call" -> if (nodeIsBehind) "0x" else "0x" + word(64) + word(1_767_211_200) + word(stored.length.toLong()) + hex(stored)
        "eth_gasPrice" -> "0x" + BigInteger.valueOf(100).toString(16)
        "eth_getBalance" -> "0x" + BigInteger("1500000000000000000").toString(16)
        "eth_getTransactionCount" -> "0x5"
        "eth_sendRawTransaction" -> Hash.sha3(params[0].asText())
        "eth_getTransactionReceipt" -> mapOf(
            "transactionHash" to params[0].asText(), "transactionIndex" to "0x0", "blockHash" to "0x" + "cd".repeat(32),
            "blockNumber" to "0x1", "cumulativeGasUsed" to "0x5208", "gasUsed" to "0x5208", "status" to status, "logs" to emptyList<Any>()
        )
        else -> throw IllegalArgumentException(method)
    }

    private fun word(value: Long) = value.toString(16).padStart(64, '0')
    private fun hex(text: String) = text.toByteArray().joinToString("") { "%02x".format(it) }.let { it.padEnd((it.length + 63) / 64 * 64, '0') }

    @Test
    fun `reads where a scene is stored`() {
        stored = "QmYwAPJzv5CZsnA625s3Xf2nemtYgPpHdWEz79ojWnPbdG"
        val (hash, timestamp) = BlockchainUtils.getScene("scene")
        assertEquals(stored, hash)
        assertEquals(BigInteger.valueOf(1_767_211_200), timestamp)
    }

    @Test
    fun `an unknown scene has no address and is no error`() = assertEquals("", BlockchainUtils.getScene("scene").first)

    @Test
    fun `an empty answer does not mean that the scene is unknown`() {
        nodeIsBehind = true
        assertThrows(Exception::class.java) { BlockchainUtils.getScene("scene") }
    }

    @Test
    fun `stores a scene with a tenth more gas than usual`() {
        BlockchainUtils.addScene("scene", "QmHash", "1".repeat(64))
        assertTrue("eth_sendRawTransaction" in calls)
        assertEquals(BigInteger.valueOf(110), BlockchainUtils.getDynamicGasPrice())
    }

    @Test
    fun `a rejected transaction does not count as stored`() {
        status = "0x0"
        assertThrows(Exception::class.java) { BlockchainUtils.addScene("scene", "QmHash", "1".repeat(64)) }
    }

    @Test
    fun `reads the balance in whole coins`() = assertEquals(BigDecimal("1.5"), BlockchainUtils.getWalletBalance("0x" + "1".repeat(40)))
}
