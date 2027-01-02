import { Injectable } from '@angular/core';
import { createPublicClient, http } from 'viem';
import { SCENE_REGISTRY_ABI } from '../contracts/scene-registry.abi';
import { environment } from '../../environments/environment';

export interface StoredScene {
  uuid: string;
  ipfsRootHash: string;
}

interface Cache {
  contract: string;
  block: number;
  scenes: StoredScene[];
}

interface Checkpoint {
  block: number;
  transactions: number;
}

const MAX_LOG_RANGE = 10_000;
const PARTS = 4;
const RETRY_DELAYS_MS = [500, 1000, 2000, 4000];
const CACHE_KEY = 'scenes';

@Injectable({ providedIn: 'root' })
export class SceneRegistryService {
  private contract = {
    address: environment.blockchain.sceneRegistry.contractAddress as `0x${string}`,
    abi: SCENE_REGISTRY_ABI
  };
  private blockchain = createPublicClient({
    transport: http(environment.blockchain.rpcUrl, { batch: true })
  });

  async getScene(uuid: string) {
    const [ipfsHash, timestamp] = await this.retry(() => this.blockchain.readContract({
      ...this.contract,
      functionName: 'getScene',
      args: [uuid]
    }));
    return { ipfsHash, timestamp: Number(timestamp) };
  }

  async findLatest(count: number): Promise<StoredScene[]> {
    const first = environment.blockchain.sceneRegistry.firstBlock;
    const latest = Number(await this.retry(() => this.blockchain.getBlockNumber()));
    const scenes = await this.readEvents(first, latest).catch(() => this.searchSinceLastVisit(first, latest, count));
    return scenes.slice(0, count);
  }

  private async searchSinceLastVisit(first: number, latest: number, count: number): Promise<StoredScene[]> {
    const contract = this.contract.address;
    const cache = this.readCache();
    const known = cache?.contract === contract && cache.block <= latest && cache.scenes.length >= count ? cache : undefined;
    const found = await this.search(known?.block ?? first, latest, count);
    const scenes = [...found, ...(known?.scenes ?? [])].slice(0, count);
    this.writeCache({ contract, block: latest, scenes });
    return scenes;
  }

  private writeCache(cache: Cache) {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(cache));
    } catch {
    }
  }

  private readCache(): Cache | undefined {
    try {
      return JSON.parse(localStorage.getItem(CACHE_KEY) ?? '') as Cache;
    } catch {
      return undefined;
    }
  }

  private async retry<T>(request: () => Promise<T>): Promise<T> {
    for (const delay of RETRY_DELAYS_MS) {
      try {
        return await request();
      } catch {
        await new Promise(resolve => setTimeout(resolve, delay));
      }
    }
    return request();
  }

  private async search(first: number, latest: number, count: number): Promise<StoredScene[]> {
    const owner = await this.retry(() => this.blockchain.readContract({ ...this.contract, functionName: 'owner' }));
    const checkpoint = async (block: number): Promise<Checkpoint> => ({
      block,
      transactions: await this.retry(() => this.blockchain.getTransactionCount({ address: owner, blockNumber: BigInt(block) }))
    });

    const found: StoredScene[] = [];
    const ranges = [await Promise.all([checkpoint(first), checkpoint(latest)])];
    while (ranges.length && found.length < count) {
      const [from, to] = ranges.pop()!;
      if (from.transactions === to.transactions) continue;

      if (to.block - from.block <= MAX_LOG_RANGE) {
        found.push(...await this.retry(() => this.readEvents(from.block + 1, to.block)));
        continue;
      }
      const step = Math.max(Math.ceil((to.block - from.block) / PARTS), MAX_LOG_RANGE);
      const blocks: number[] = [];
      for (let block = from.block + step; block < to.block; block += step) blocks.push(block);
      const points = [from, ...await Promise.all(blocks.map(checkpoint)), to];
      for (let i = 1; i < points.length; i++) ranges.push([points[i - 1], points[i]]);
    }
    return found;
  }

  private async readEvents(fromBlock: number, toBlock: number): Promise<StoredScene[]> {
    const events = await this.blockchain.getContractEvents({
      ...this.contract,
      eventName: 'SceneAdded',
      fromBlock: BigInt(fromBlock),
      toBlock: BigInt(toBlock),
      strict: true
    });
    return events.map(({ args }) => ({ uuid: args.uuid, ipfsRootHash: args.ipfsRootHash })).reverse();
  }
}
