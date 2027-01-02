package org.ctc.shared.utils

import org.ctc.shared.constants.SystemConstants.BASE_URL
import org.ctc.shared.contract.SceneRegistry
import org.web3j.crypto.Credentials
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.response.TransactionReceipt
import org.web3j.protocol.http.HttpService
import org.web3j.tuples.generated.Tuple2
import org.web3j.tx.RawTransactionManager
import org.web3j.tx.gas.ContractGasProvider
import org.web3j.utils.Convert
import java.math.BigDecimal
import java.math.BigInteger

object BlockchainUtils {
    private val RPC_URL = System.getenv("POLYGON_RPC_URL") ?: "$BASE_URL/rpc/"
    private const val DEFAULT_CONTRACT_ADDRESS = "0x0000000000000000000000000000000000000000"
    private const val DEFAULT_CHAIN_ID = 137L

    private val web3: Web3j by lazy {
        Web3j.build(HttpService(RPC_URL))
    }

    private val gasProvider: ContractGasProvider by lazy {
        object : ContractGasProvider {
            private val gasLimit = BigInteger.valueOf(3_000_000)

            override fun getGasPrice(contractFunc: String?): BigInteger {
                val networkGasPrice = web3.ethGasPrice().send().gasPrice
                val adjusted = BigDecimal(networkGasPrice).multiply(BigDecimal("1.1"))

                return adjusted.toBigInteger()
            }

            @Deprecated("Use getGasPrice(contractFunc) instead")
            override fun getGasPrice(): BigInteger = getGasPrice(null)

            override fun getGasLimit(contractFunc: String?): BigInteger = gasLimit

            @Deprecated("Use getGasLimit(contractFunc) instead")
            override fun getGasLimit(): BigInteger = gasLimit
        }
    }

    private val readonlyRegistry: SceneRegistry by lazy {
        val dummyCredentials = Credentials.create("0".repeat(64))
        val dummyTxManager = RawTransactionManager(web3, dummyCredentials, DEFAULT_CHAIN_ID)
        SceneRegistry.load(DEFAULT_CONTRACT_ADDRESS, web3, dummyTxManager, gasProvider)
    }

    fun getScene(uuid: String): Pair<String, BigInteger> {
        val result: Tuple2<String, BigInteger> = readonlyRegistry.getScene(uuid).send()
        return result.component1() to result.component2()
    }

    fun addScene(uuid: String, ipfsRootHash: String, secretKey: String): TransactionReceipt {
        val credentials = Credentials.create(secretKey)
        val txManager = RawTransactionManager(web3, credentials, DEFAULT_CHAIN_ID)
        val registry = SceneRegistry.load(DEFAULT_CONTRACT_ADDRESS, web3, txManager, gasProvider)
        return registry.addScene(uuid, ipfsRootHash).send()
    }

    fun deploySceneRegistry(secretKey: String): String {
        val credentials = Credentials.create(secretKey)
        val txManager = RawTransactionManager(web3, credentials, DEFAULT_CHAIN_ID)
        val contract = SceneRegistry.deploy(web3, txManager, gasProvider).send()
        return contract.contractAddress
    }

    fun getWalletBalance(address: String): BigDecimal {
        val ethGetBalance = web3.ethGetBalance(address, DefaultBlockParameterName.LATEST).send()
        val balanceInWei = ethGetBalance.balance
        return Convert.fromWei(balanceInWei.toString(), Convert.Unit.ETHER)
    }

    fun getDynamicGasPrice(): BigInteger {
        return gasProvider.getGasPrice("addScene")
    }
}
