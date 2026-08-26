import random
import time

from database.db import SessionLocal
from database.models import PacketMetrics


# Global dictionary
latest_stats = {
    "sent": 0,
    "delivered": 0,
    "dropped": 0,
    "packet_loss": 0,
}


def simulate_packet_route(message):
    packets = []

    delivered = 0
    dropped = 0

    TOTAL_PACKETS = 20

    db = SessionLocal()

    try:
        for i in range(1, TOTAL_PACKETS + 1):
            start_time = time.time()

            time.sleep(0.15)

            status = random.choice(
                [
                    "Delivered",
                    "Delivered",
                    "Delivered",
                    "Dropped",
                ]
            )

            if status == "Delivered":
                delivered += 1
            else:
                dropped += 1

            delivery_time = round(time.time() - start_time, 3)

            packet_id = f"{message}-{i}"

            packets.append(
                {
                    "packet": i,
                    "status": status,
                    "time": round(time.time(), 2),
                }
            )

            db.add(
                PacketMetrics(
                    packet_id=packet_id,
                    status=status,
                    hop_count=random.randint(1, 5),
                    ttl=random.randint(5, 10),
                    delivery_time=delivery_time,
                )
            )

        db.commit()

    except Exception:
        db.rollback()
        raise

    finally:
        db.close()

    loss = round((dropped / TOTAL_PACKETS) * 100, 2)

    # Update the existing dictionary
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
        "packet_history": packets,
    }