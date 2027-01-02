package org.ctc.api.service

import org.ctc.api.AbstractTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNotNull
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.test.assertEquals

// Writes to the real blockchain and costs POL
@EnabledIfEnvironmentVariable(named = "POLYGON_SECRET_KEY", matches = ".+")
@SpringBootTest(
    classes = [PolygonService::class]
)
class PolygonTest : AbstractTest() {
    @Autowired
    private lateinit var polygonService: PolygonService
    private val testUuid = UUID.randomUUID().toString()
    private val ipfsRootToStore = "QmYwAPJzv5CZsnA625s3Xf2nemtYgPpHdWEz79ojWnPbdG"

    @Test
    @Order(0)
    @Disabled
    fun `should deploy SceneRegistry contract`() {
        val contract = polygonService.deploySceneRegistry()
        println("SceneRegistry deployed at address: $contract")
    }

    @Test
    @Order(1)
    fun `should store IPFS root hash with UUID on Polygon`() {
        val receipt = polygonService.addScene(testUuid, ipfsRootToStore)
        println("Stored scene with txHash: ${receipt.transactionHash}")
        assertNotNull(receipt)
    }

    @Test
    @Order(2)
    fun `should retrieve stored scene by UUID from Polygon`() {
        val (ipfsHash, timestamp) = polygonService.getScene(testUuid)

        val timestampInstant = Instant.ofEpochSecond(timestamp.toLong())
        val formattedDate = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(timestampInstant)

        println("Scene UUID: $testUuid")
        println("IPFS Root Hash: $ipfsHash")
        println("Timestamp: $timestamp ($formattedDate)")

        assertEquals(ipfsRootToStore, ipfsHash)
        assertTrue(timestamp > BigInteger.ZERO, "Timestamp must be greater than 0")
    }
}