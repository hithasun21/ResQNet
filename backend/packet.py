class Packet:
    def __init__(self, packet_id, source, destination,
                 latitude, longitude,
                 ttl, hop_count, message):

        self.packet_id = packet_id
        self.source = source
        self.destination = destination
        self.latitude = latitude
        self.longitude = longitude
        self.ttl = ttl
        self.hop_count = hop_count
        self.message = message