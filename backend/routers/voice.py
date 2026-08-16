from fastapi import APIRouter

router = APIRouter()

@router.post("/voice-sos")
def voice_sos():

    return {
        "message": "Voice SOS detected"
    }