package com.resqnet.models

/** Types of packets traversing the ResQNet MANET mesh. */
enum class PacketType {
    SOS_ALERT,
    ACKNOWLEDGEMENT,
    HEARTBEAT,
    GATEWAY_ANNOUNCEMENT,
    ANALYTICS_SYNC,
    DISASTER_CONTEXT_REQUEST
}
