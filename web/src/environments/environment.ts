export const environment = {
  production: false,

  maps: {
    // Replaced from .env by build.sh
    apiKey: 'GOOGLE_MAPS_KEY',
    defaultCenter: { lat: 51.1657, lng: 10.4515 },
    defaultZoom: 6,
    maxZoom: 30,
    mapId: 'DEMO_MAP_ID'
  },

  c2pa: {
    version: '0.30.9',
    cdnBase: 'https://cdn.jsdelivr.net/npm/c2pa'
  },

  ipfs: {
    gateway: 'https://ctc.example.org/ipfs/'
  },

  blockchain: {
    rpcUrl: 'https://ctc.example.org/rpc/',
    sceneRegistry: {
      contractAddress: '0x0000000000000000000000000000000000000000',
      firstBlock: 0
    }
  },

  score: {
    k: 0.20,

    sync: {
      levels: [
        { max: 250, points: 1 },
        { max: 500, points: 0.5 },
        { max: Infinity, points: 0 }
      ]
    },

    witness: {
      levels: [
        { min: 2, points: 1 },
        { min: 1, points: 0.5 },
        { min: 0, points: 0 }
      ]
    },

    grading: [
      { min: 80, grade: 'A' },
      { min: 60, grade: 'B' },
      { min: 40, grade: 'C' },
      { min: 20, grade: 'D' },
      { min: 0, grade: 'E' }
    ]
  }
};
