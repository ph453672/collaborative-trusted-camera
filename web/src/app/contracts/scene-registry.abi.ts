export const SCENE_REGISTRY_ABI = [
  {
    inputs: [{ internalType: 'string', name: 'uuid', type: 'string' }],
    name: 'getScene',
    outputs: [
      { internalType: 'string', name: '', type: 'string' },
      { internalType: 'uint256', name: '', type: 'uint256' },
    ],
    stateMutability: 'view',
    type: 'function',
  },
  {
    inputs: [],
    name: 'owner',
    outputs: [{ internalType: 'address', name: '', type: 'address' }],
    stateMutability: 'view',
    type: 'function',
  },
  {
    anonymous: false,
    inputs: [
      { indexed: false, internalType: 'string', name: 'uuid', type: 'string' },
      { indexed: false, internalType: 'string', name: 'ipfsRootHash', type: 'string' },
      { indexed: false, internalType: 'uint256', name: 'timestamp', type: 'uint256' },
    ],
    name: 'SceneAdded',
    type: 'event',
  },
] as const;
