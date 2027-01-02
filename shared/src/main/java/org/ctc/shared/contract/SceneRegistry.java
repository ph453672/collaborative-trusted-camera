package org.ctc.shared.contract;

import io.reactivex.Flowable;
import io.reactivex.functions.Function;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.RemoteCall;
import org.web3j.protocol.core.RemoteFunctionCall;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.BaseEventResponse;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tuples.generated.Tuple2;
import org.web3j.tx.Contract;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;

/**
 * <p>Auto generated code.
 * <p><strong>Do not modify!</strong>
 * <p>Please use the <a href="https://docs.web3j.io/command_line.html">web3j command line tools</a>,
 * or the org.web3j.codegen.SolidityFunctionWrapperGenerator in the 
 * <a href="https://github.com/web3j/web3j/tree/master/codegen">codegen module</a> to update.
 *
 * <p>Generated with web3j version 5.0.0.
 */
@SuppressWarnings("rawtypes")
public class SceneRegistry extends Contract {
    public static final String BINARY = "608060405234801561000f575f80fd5b503360015f6101000a81548173ffffffffffffffffffffffffffffffffffffffff021916908373ffffffffffffffffffffffffffffffffffffffff160217905550610b928061005d5f395ff3fe608060405234801561000f575f80fd5b506004361061004a575f3560e01c8063400c06ef1461004e578063474324a51461007f5780638da5cb5b146100b0578063d5f17c1e146100ce575b5f80fd5b6100686004803603810190610063919061055b565b6100ea565b604051610076929190610634565b60405180910390f35b6100996004803603810190610094919061055b565b6101a7565b6040516100a7929190610634565b60405180910390f35b6100b8610266565b6040516100c591906106a1565b60405180910390f35b6100e860048036038101906100e391906106ba565b61028b565b005b5f818051602081018201805184825260208301602085012081835280955050505050505f91509050805f0180546101209061075d565b80601f016020809104026020016040519081016040528092919081815260200182805461014c9061075d565b80156101975780601f1061016e57610100808354040283529160200191610197565b820191905f5260205f20905b81548152906001019060200180831161017a57829003601f168201915b5050505050908060010154905082565b60605f805f846040516101ba91906107c7565b90815260200160405180910390209050805f0181600101548180546101de9061075d565b80601f016020809104026020016040519081016040528092919081815260200182805461020a9061075d565b80156102555780601f1061022c57610100808354040283529160200191610255565b820191905f5260205f20905b81548152906001019060200180831161023857829003601f168201915b505050505091509250925050915091565b60015f9054906101000a900473ffffffffffffffffffffffffffffffffffffffff1681565b60015f9054906101000a900473ffffffffffffffffffffffffffffffffffffffff1673ffffffffffffffffffffffffffffffffffffffff163373ffffffffffffffffffffffffffffffffffffffff161461031a576040517f08c379a000000000000000000000000000000000000000000000000000000000815260040161031190610827565b60405180910390fd5b5f808360405161032a91906107c7565b9081526020016040518091039020600101541461037c576040517f08c379a00000000000000000000000000000000000000000000000000000000081526004016103739061088f565b60405180910390fd5b6040518060400160405280828152602001428152505f836040516103a091906107c7565b90815260200160405180910390205f820151815f0190816103c19190610a4a565b50602082015181600101559050507fd3b5cfd1b61c948e6db90bb391b0ba5d4777f6e981c6a5bee4393da2dd8b5dcb82824260405161040293929190610b19565b60405180910390a15050565b5f604051905090565b5f80fd5b5f80fd5b5f80fd5b5f80fd5b5f601f19601f8301169050919050565b7f4e487b71000000000000000000000000000000000000000000000000000000005f52604160045260245ffd5b61046d82610427565b810181811067ffffffffffffffff8211171561048c5761048b610437565b5b80604052505050565b5f61049e61040e565b90506104aa8282610464565b919050565b5f67ffffffffffffffff8211156104c9576104c8610437565b5b6104d282610427565b9050602081019050919050565b828183375f83830152505050565b5f6104ff6104fa846104af565b610495565b90508281526020810184848401111561051b5761051a610423565b5b6105268482856104df565b509392505050565b5f82601f8301126105425761054161041f565b5b81356105528482602086016104ed565b91505092915050565b5f602082840312156105705761056f610417565b5b5f82013567ffffffffffffffff81111561058d5761058c61041b565b5b6105998482850161052e565b91505092915050565b5f81519050919050565b5f82825260208201905092915050565b5f5b838110156105d95780820151818401526020810190506105be565b5f8484015250505050565b5f6105ee826105a2565b6105f881856105ac565b93506106088185602086016105bc565b61061181610427565b840191505092915050565b5f819050919050565b61062e8161061c565b82525050565b5f6040820190508181035f83015261064c81856105e4565b905061065b6020830184610625565b9392505050565b5f73ffffffffffffffffffffffffffffffffffffffff82169050919050565b5f61068b82610662565b9050919050565b61069b81610681565b82525050565b5f6020820190506106b45f830184610692565b92915050565b5f80604083850312156106d0576106cf610417565b5b5f83013567ffffffffffffffff8111156106ed576106ec61041b565b5b6106f98582860161052e565b925050602083013567ffffffffffffffff81111561071a5761071961041b565b5b6107268582860161052e565b9150509250929050565b7f4e487b71000000000000000000000000000000000000000000000000000000005f52602260045260245ffd5b5f600282049050600182168061077457607f821691505b60208210810361078757610786610730565b5b50919050565b5f81905092915050565b5f6107a1826105a2565b6107ab818561078d565b93506107bb8185602086016105bc565b80840191505092915050565b5f6107d28284610797565b915081905092915050565b7f4e6f7420636f6e7472616374206f776e657200000000000000000000000000005f82015250565b5f6108116012836105ac565b915061081c826107dd565b602082019050919050565b5f6020820190508181035f83015261083e81610805565b9050919050565b7f5363656e6520616c7265616479206578697374730000000000000000000000005f82015250565b5f6108796014836105ac565b915061088482610845565b602082019050919050565b5f6020820190508181035f8301526108a68161086d565b9050919050565b5f819050815f5260205f209050919050565b5f6020601f8301049050919050565b5f82821b905092915050565b5f600883026109097fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff826108ce565b61091386836108ce565b95508019841693508086168417925050509392505050565b5f819050919050565b5f61094e6109496109448461061c565b61092b565b61061c565b9050919050565b5f819050919050565b61096783610934565b61097b61097382610955565b8484546108da565b825550505050565b5f90565b61098f610983565b61099a81848461095e565b505050565b5b818110156109bd576109b25f82610987565b6001810190506109a0565b5050565b601f821115610a02576109d3816108ad565b6109dc846108bf565b810160208510156109eb578190505b6109ff6109f7856108bf565b83018261099f565b50505b505050565b5f82821c905092915050565b5f610a225f1984600802610a07565b1980831691505092915050565b5f610a3a8383610a13565b9150826002028217905092915050565b610a53826105a2565b67ffffffffffffffff811115610a6c57610a6b610437565b5b610a76825461075d565b610a818282856109c1565b5f60209050601f831160018114610ab2575f8415610aa0578287015190505b610aaa8582610a2f565b865550610b11565b601f198416610ac0866108ad565b5f5b82811015610ae757848901518255600182019150602085019450602081019050610ac2565b86831015610b045784890151610b00601f891682610a13565b8355505b6001600288020188555050505b505050505050565b5f6060820190508181035f830152610b3181866105e4565b90508181036020830152610b4581856105e4565b9050610b546040830184610625565b94935050505056fea2646970667358221220f8012bda8fd5988b0a85a57a91cc86d4f59150eddfb523d0391bd16418598fd864736f6c63430008150033";

    public static final String FUNC_GETSCENE = "getScene";

    public static final String FUNC_OWNER = "owner";

    public static final String FUNC_SCENES = "scenes";

    public static final String FUNC_ADDSCENE = "addScene";

    public static final Event SCENEADDED_EVENT = new Event("SceneAdded", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Utf8String>() {}, new TypeReference<Utf8String>() {}, new TypeReference<Uint256>() {}));
    ;

    @Deprecated
    protected SceneRegistry(String contractAddress, Web3j web3j, Credentials credentials, BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    protected SceneRegistry(String contractAddress, Web3j web3j, Credentials credentials, ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, credentials, contractGasProvider);
    }

    @Deprecated
    protected SceneRegistry(String contractAddress, Web3j web3j, TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    protected SceneRegistry(String contractAddress, Web3j web3j, TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public List<SceneAddedEventResponse> getSceneAddedEvents(TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = extractEventParametersWithLog(SCENEADDED_EVENT, transactionReceipt);
        ArrayList<SceneAddedEventResponse> responses = new ArrayList<SceneAddedEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            SceneAddedEventResponse typedResponse = new SceneAddedEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.uuid = (String) eventValues.getNonIndexedValues().get(0).getValue();
            typedResponse.ipfsRootHash = (String) eventValues.getNonIndexedValues().get(1).getValue();
            typedResponse.timestamp = (BigInteger) eventValues.getNonIndexedValues().get(2).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public Flowable<SceneAddedEventResponse> sceneAddedEventFlowable(EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(new Function<Log, SceneAddedEventResponse>() {
            @Override
            public SceneAddedEventResponse apply(Log log) {
                Contract.EventValuesWithLog eventValues = extractEventParametersWithLog(SCENEADDED_EVENT, log);
                SceneAddedEventResponse typedResponse = new SceneAddedEventResponse();
                typedResponse.log = log;
                typedResponse.uuid = (String) eventValues.getNonIndexedValues().get(0).getValue();
                typedResponse.ipfsRootHash = (String) eventValues.getNonIndexedValues().get(1).getValue();
                typedResponse.timestamp = (BigInteger) eventValues.getNonIndexedValues().get(2).getValue();
                return typedResponse;
            }
        });
    }

    public Flowable<SceneAddedEventResponse> sceneAddedEventFlowable(DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(SCENEADDED_EVENT));
        return sceneAddedEventFlowable(filter);
    }

    public RemoteFunctionCall<Tuple2<String, BigInteger>> getScene(String uuid) {
        final org.web3j.abi.datatypes.Function function = new org.web3j.abi.datatypes.Function(FUNC_GETSCENE, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Utf8String(uuid)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Utf8String>() {}, new TypeReference<Uint256>() {}));
        return new RemoteFunctionCall<Tuple2<String, BigInteger>>(function,
                new Callable<Tuple2<String, BigInteger>>() {
                    @Override
                    public Tuple2<String, BigInteger> call() throws Exception {
                        List<Type> results = executeCallMultipleValueReturn(function);
                        return new Tuple2<String, BigInteger>(
                                (String) results.get(0).getValue(), 
                                (BigInteger) results.get(1).getValue());
                    }
                });
    }

    public RemoteFunctionCall<String> owner() {
        final org.web3j.abi.datatypes.Function function = new org.web3j.abi.datatypes.Function(FUNC_OWNER, 
                Arrays.<Type>asList(), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Address>() {}));
        return executeRemoteCallSingleValueReturn(function, String.class);
    }

    public RemoteFunctionCall<Tuple2<String, BigInteger>> scenes(String param0) {
        final org.web3j.abi.datatypes.Function function = new org.web3j.abi.datatypes.Function(FUNC_SCENES, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Utf8String(param0)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Utf8String>() {}, new TypeReference<Uint256>() {}));
        return new RemoteFunctionCall<Tuple2<String, BigInteger>>(function,
                new Callable<Tuple2<String, BigInteger>>() {
                    @Override
                    public Tuple2<String, BigInteger> call() throws Exception {
                        List<Type> results = executeCallMultipleValueReturn(function);
                        return new Tuple2<String, BigInteger>(
                                (String) results.get(0).getValue(), 
                                (BigInteger) results.get(1).getValue());
                    }
                });
    }

    public RemoteFunctionCall<TransactionReceipt> addScene(String uuid, String ipfsRootHash) {
        final org.web3j.abi.datatypes.Function function = new org.web3j.abi.datatypes.Function(
                FUNC_ADDSCENE, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Utf8String(uuid), 
                new org.web3j.abi.datatypes.Utf8String(ipfsRootHash)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    @Deprecated
    public static SceneRegistry load(String contractAddress, Web3j web3j, Credentials credentials, BigInteger gasPrice, BigInteger gasLimit) {
        return new SceneRegistry(contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    @Deprecated
    public static SceneRegistry load(String contractAddress, Web3j web3j, TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        return new SceneRegistry(contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    public static SceneRegistry load(String contractAddress, Web3j web3j, Credentials credentials, ContractGasProvider contractGasProvider) {
        return new SceneRegistry(contractAddress, web3j, credentials, contractGasProvider);
    }

    public static SceneRegistry load(String contractAddress, Web3j web3j, TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        return new SceneRegistry(contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public static RemoteCall<SceneRegistry> deploy(Web3j web3j, Credentials credentials, ContractGasProvider contractGasProvider) {
        return deployRemoteCall(SceneRegistry.class, web3j, credentials, contractGasProvider, BINARY, "");
    }

    public static RemoteCall<SceneRegistry> deploy(Web3j web3j, TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        return deployRemoteCall(SceneRegistry.class, web3j, transactionManager, contractGasProvider, BINARY, "");
    }

    @Deprecated
    public static RemoteCall<SceneRegistry> deploy(Web3j web3j, Credentials credentials, BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(SceneRegistry.class, web3j, credentials, gasPrice, gasLimit, BINARY, "");
    }

    @Deprecated
    public static RemoteCall<SceneRegistry> deploy(Web3j web3j, TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(SceneRegistry.class, web3j, transactionManager, gasPrice, gasLimit, BINARY, "");
    }

    public static class SceneAddedEventResponse extends BaseEventResponse {
        public String uuid;

        public String ipfsRootHash;

        public BigInteger timestamp;
    }
}
