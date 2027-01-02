#!/bin/sh
set -e

# Without this anybody could fetch foreign content through this domain
ipfs config --json Gateway.NoFetch true

ipfs config --json AutoConf.Enabled true
ipfs config --json Bootstrap '["auto"]'
ipfs config --json DNS.Resolvers '{".": "https://cloudflare-dns.com/dns-query"}'
ipfs config --json Ipns.DelegatedPublishers '["auto"]'
ipfs config --json Routing.DelegatedRouters '["auto"]'
ipfs config --json Addresses.Swarm '["/ip4/0.0.0.0/tcp/4001"]'
ipfs config --json Addresses.AppendAnnounce '["/dns4/ctc.example.org/tcp/4001", "/dns6/ctc.example.org/tcp/4001", "/dns4/ctc.example.org/tcp/443/tls/http"]'
ipfs config --json Swarm.Transports.Network.QUIC false
ipfs config --json Swarm.Transports.Network.WebTransport false
ipfs config --json Swarm.Transports.Network.WebRTCDirect false
ipfs config Provide.Strategy roots

ipfs config --json Addresses.NoAnnounce '["/ip4/10.0.0.0/ipcidr/8", "/ip4/100.64.0.0/ipcidr/10", "/ip4/169.254.0.0/ipcidr/16", "/ip4/172.16.0.0/ipcidr/12", "/ip4/192.168.0.0/ipcidr/16", "/ip6/fc00::/ipcidr/7", "/ip6/fe80::/ipcidr/10"]'
# Without 172.16.0.0/12: requests from outside arrive through Docker with such an address
ipfs config --json Swarm.AddrFilters '["/ip4/10.0.0.0/ipcidr/8", "/ip4/100.64.0.0/ipcidr/10", "/ip4/169.254.0.0/ipcidr/16", "/ip4/192.168.0.0/ipcidr/16", "/ip6/fc00::/ipcidr/7", "/ip6/fe80::/ipcidr/10"]'
ipfs config --json Discovery.MDNS.Enabled false
ipfs config --json Swarm.DisableNatPortMap true

ipfs config Routing.Type autoclient
ipfs config --json Swarm.RelayService.Enabled false
ipfs config --json AutoTLS.Enabled false
ipfs config --json Provide.DHT.MaxWorkers 2
ipfs config --json Provide.DHT.DedicatedPeriodicWorkers 1
ipfs config --json Provide.DHT.DedicatedBurstWorkers 1
ipfs config --json Provide.DHT.MaxProvideConnsPerWorker 3
ipfs config --json Swarm.ConnMgr '{"Type": "basic", "LowWater": 20, "HighWater": 50, "GracePeriod": "20s"}'
cat > "$IPFS_PATH/libp2p-resource-limit-overrides.json" <<LIMITS
{
  "System": { "Conns": 100, "ConnsInbound": 60, "ConnsOutbound": 70 },
  "Transient": { "Conns": 16, "ConnsInbound": 8, "ConnsOutbound": 8 }
}
LIMITS
