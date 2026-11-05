#!/bin/sh
# Prepares the local Bitcoin regtest network for the demo and then mines a block every BLOCK_INTERVAL seconds
# (on regtest nobody else mines, so without this payments would stay CONFIRMING forever).
set -e

CLI="bitcoin-cli -regtest -rpcconnect=bitcoind -rpcuser=$BITCOIN_RPC_USER -rpcpassword=$BITCOIN_RPC_PASSWORD"

until $CLI getblockchaininfo >/dev/null 2>&1; do
  echo "waiting for bitcoind..."
  sleep 2
done

# One custodial wallet per demo client + the merchant wallet + a miner wallet that owns the coins.
for wallet in miner merchant alice bob dave; do
  $CLI -named createwallet wallet_name="$wallet" load_on_startup=true >/dev/null 2>&1 \
    || $CLI loadwallet "$wallet" >/dev/null 2>&1 \
    || true
done

MINER_ADDRESS=$($CLI -rpcwallet=miner getnewaddress)

if [ "$($CLI getblockcount)" -lt 101 ]; then
  echo "First start: mining 101 blocks and funding demo wallets"
  $CLI generatetoaddress 101 "$MINER_ADDRESS" >/dev/null
  fund() {
    $CLI -rpcwallet=miner sendtoaddress "$($CLI -rpcwallet="$1" getnewaddress)" "$2" >/dev/null
  }
  fund alice 1.5
  fund bob 0.0001
  fund dave 1
  $CLI generatetoaddress 1 "$MINER_ADDRESS" >/dev/null
fi

echo "Regtest ready. Balances: alice=$($CLI -rpcwallet=alice getbalance) bob=$($CLI -rpcwallet=bob getbalance) dave=$($CLI -rpcwallet=dave getbalance)"
echo "Mining one block every ${BLOCK_INTERVAL}s"
while true; do
  sleep "$BLOCK_INTERVAL"
  $CLI generatetoaddress 1 "$MINER_ADDRESS" >/dev/null
done
