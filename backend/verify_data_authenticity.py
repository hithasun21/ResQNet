import urllib.request
import json

def main():
    pa = json.loads(urllib.request.urlopen('http://localhost:8000/packet-analytics').read().decode())
    lp = json.loads(urllib.request.urlopen('http://localhost:8000/live-packets').read().decode())
    db = json.loads(urllib.request.urlopen('http://localhost:8000/dashboard').read().decode())
    pkts = json.loads(urllib.request.urlopen('http://localhost:8000/packets?limit=5').read().decode())

    print("Packet Analytics (/packet-analytics):", pa)
    print("Live Packets (/live-packets):", lp)
    print("Dashboard (/dashboard):", db)
    print(f"Packets (/packets?limit=5) returned {len(pkts)} items")
    if pkts:
        print("Sample Packet:", pkts[0])

    assert pa['total_packets'] == lp['sent'], f"Mismatch total: {pa['total_packets']} vs {lp['sent']}"
    assert pa['delivered_packets'] == lp['delivered'], f"Mismatch delivered: {pa['delivered_packets']} vs {lp['delivered']}"
    assert pa['dropped_packets'] == lp['dropped'], f"Mismatch dropped: {pa['dropped_packets']} vs {lp['dropped']}"

    print("\n=======================================================")
    print("VERIFICATION SUCCESS: All endpoints agree on real data!")
    print("=======================================================")

if __name__ == "__main__":
    main()
