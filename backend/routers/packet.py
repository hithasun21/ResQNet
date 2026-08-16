from fastapi import APIRouter

from services.packet_simulator import simulate_packet_route

router = APIRouter()

@router.post("/packet-drop")
def packet_drop(message:str):

    return simulate_packet_route(message)