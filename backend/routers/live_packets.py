from fastapi import APIRouter
from services.packet_simulator import latest_stats
import random

router = APIRouter()

@router.get("/live-packets")
def get_live_packets():

    sent = 20
    dropped = random.randint(0,5)
    delivered = sent - dropped

    latest_stats["sent"] = sent
    latest_stats["delivered"] = delivered
    latest_stats["dropped"] = dropped
    latest_stats["packet_loss"] = round((dropped/sent)*100,2)

    return latest_stats