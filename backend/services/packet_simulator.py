import random
import time

# Global dictionary
latest_stats = {
    "sent": 0,
    "delivered": 0,
    "dropped": 0,
    "packet_loss": 0
}

def simulate_packet_route(message):

    packets = []

    delivered = 0
    dropped = 0

    TOTAL_PACKETS = 20

    for i in range(1, TOTAL_PACKETS + 1):

        time.sleep(0.15)

        status = random.choice([
            "Delivered",
            "Delivered",
            "Delivered",
            "Dropped"
        ])

        if status == "Delivered":
            delivered += 1
        else:
            dropped += 1

        packets.append({
            "packet": i,
            "status": status,
            "time": round(time.time(), 2)
        })

    loss = round((dropped / TOTAL_PACKETS) * 100, 2)

    # IMPORTANT: Update the existing dictionary
    latest_stats["sent"] = TOTAL_PACKETS
    latest_stats["delivered"] = delivered
    latest_stats["dropped"] = dropped
    latest_stats["packet_loss"] = loss

    return {
        "message": message,
        "total_packets": TOTAL_PACKETS,
        "delivered": delivered,
        "dropped": dropped,
        "packet_loss": loss,
        "packet_history": packets
    }