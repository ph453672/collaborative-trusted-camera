// SPDX-License-Identifier: MIT
pragma solidity ^0.8.0;

contract SceneRegistry {
    struct SceneReference {
        string ipfsRootHash;
        uint256 timestamp;
    }

    mapping(string => SceneReference) public scenes;
    address public owner;

    event SceneAdded(string uuid, string ipfsRootHash, uint256 timestamp);

    modifier onlyOwner() {
        require(msg.sender == owner, "Not contract owner");
        _;
    }

    constructor() {
        owner = msg.sender;
    }

    function addScene(string memory uuid, string memory ipfsRootHash) public onlyOwner {
        require(scenes[uuid].timestamp == 0, "Scene already exists");

        scenes[uuid] = SceneReference({
            ipfsRootHash: ipfsRootHash,
            timestamp: block.timestamp
        });

        emit SceneAdded(uuid, ipfsRootHash, block.timestamp);
    }

    function getScene(string memory uuid) public view returns (string memory, uint256) {
        SceneReference storage scene = scenes[uuid];

        return (scene.ipfsRootHash, scene.timestamp);
    }
}