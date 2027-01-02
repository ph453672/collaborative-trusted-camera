package org.ctc.api.service

import org.ctc.shared.utils.BlockchainUtils
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.web3j.crypto.Credentials
import org.web3j.protocol.core.methods.response.TransactionReceipt
import org.web3j.utils.Convert
import java.math.BigInteger
import java.math.RoundingMode

@Service
class PolygonService {
    @Value("\${polygon.secret-key}")
    private lateinit var secretKey: String

    private val logger = LoggerFactory.getLogger(PolygonService::class.java)

    fun canStore(): Boolean = PRIVATE_KEY.matches(secretKey)

    @PostConstruct
    fun checkKey() {
        if (!canStore()) {
            logger.warn("POLYGON_SECRET_KEY is missing or not a private key (64 characters, 0-9 and a-f). New scenes wait.")
        }
    }

    fun deploySceneRegistry(): String {
        return BlockchainUtils.deploySceneRegistry(secretKey)
    }

    fun addScene(uuid: String, ipfsRootHash: String): TransactionReceipt {
        val receipt = BlockchainUtils.addScene(uuid, ipfsRootHash, secretKey)

        runCatching { logCosts(uuid, receipt) }
        return receipt
    }

    private fun logCosts(uuid: String, receipt: TransactionReceipt) {
        val credentials = Credentials.create(secretKey)
        val address = credentials.address
        val balance = BlockchainUtils.getWalletBalance(address)

        val gasUsed = receipt.gasUsed
        val gasPrice = BlockchainUtils.getDynamicGasPrice()
        val costWei = gasUsed.multiply(gasPrice)
        val costMatic = Convert.fromWei(costWei.toBigDecimal(), Convert.Unit.ETHER)

        val possibleTxs = balance.divide(costMatic, 0, RoundingMode.FLOOR)

        logger.info(
        """
            
        ── Scene stored ───────────────────────────────────────────
          Scene ID       : {}
          Wallet Address : {}
          Balance        : {} POL
          Last Tx Cost   : {} POL
          Gas Used       : {}
          Gas Price      : {} Wei (≈ {} Gwei)
          Remaining Tx   : {} (estimated)
        ──────────────────────────────────────────────────────────
        """.trimIndent(),
            uuid,
            address,
            balance,
            costMatic,
            gasUsed,
            gasPrice,
            Convert.fromWei(gasPrice.toBigDecimal(), Convert.Unit.GWEI),
            possibleTxs
        )
    }

    fun getScene(uuid: String): Pair<String, BigInteger> {
        return BlockchainUtils.getScene(uuid)
    }

    private companion object {
        val PRIVATE_KEY = Regex("(0x)?[0-9a-fA-F]{64}")
    }
}
