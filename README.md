# ResQNet: Crowdsourced Disaster Preparedness & Real-Time SOS Mesh Network

[![Platform](https://img.shields.io/badge/Platform-Android-green)](https://developer.android.com/)
[![Language](https://img.shields.io/badge/Language-Kotlin-purple)](https://kotlinlang.org/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI-blue)](https://fastapi.tiangolo.com/)
[![Dashboard](https://img.shields.io/badge/Dashboard-Next.js-black)](https://nextjs.org/)
[![Networking](https://img.shields.io/badge/Networking-Wi--Fi%20Direct-orange)](https://developer.android.com/develop/connectivity/wifi/wifip2p)

**ResQNet** is a crowdsourced disaster preparedness and real-time emergency communication system designed to enable SOS transmission even when conventional internet connectivity and cellular infrastructure are unavailable.

The system uses Wi-Fi Direct-based Peer-to-Peer (P2P) communication, Mobile Ad Hoc Networking (MANET), and Delay-Tolerant Networking (DTN) to relay emergency messages between nearby Android devices until an internet-connected gateway becomes available.

The collected emergency information is transmitted to a FastAPI backend and presented through a centralized Next.js monitoring dashboard.

---

## 1. Problem Statement

During natural disasters and large-scale emergencies, conventional communication infrastructure such as cellular networks and internet connectivity may become unavailable or unreliable.

This creates significant challenges for:
- Communicating emergency situations.
- Sharing victims' geographical locations.
- Coordinating rescue and relief operations.
- Delivering SOS messages when internet connectivity is unavailable.

ResQNet addresses these challenges through a decentralized, device-to-device emergency communication network that facilitates message forwarding and eventual cloud synchronization.

## 2. Project Objectives

- Develop an Android-based emergency SOS application.
- Enable offline communication through Wi-Fi Direct.
- Establish peer-to-peer communication between nearby devices.
- Implement store-and-forward message delivery using DTN principles.
- Capture victim location information during SOS generation.
- Provide voice-triggered emergency activation.
- Prioritize emergency messages using disaster context and severity analysis.
- Synchronize emergency packets with a centralized backend whenever internet connectivity becomes available.
- Provide a real-time monitoring dashboard for emergency response visibility.

## 3. Key Features

### Android Application
- Manual SOS generation.
- Live GPS location acquisition.
- Wi-Fi Direct peer discovery and communication.
- Offline SOS queuing.
- Store-and-forward packet delivery.
- Voice-triggered SOS detection using offline speech recognition.
- Silent Emergency Mode.
- Gateway and peer connectivity monitoring.

### Mesh Communication
- Device-to-device communication without requiring an internet connection.
- Dynamic peer discovery.
- SOS packet forwarding.
- Hop-count tracking and Time-to-Live (TTL) management.
- DTN-based message storage and retransmission.

### Backend
- FastAPI-based REST API.
- SOS packet ingestion.
- Packet synchronization.
- Emergency alert retrieval.
- Acknowledgement handling.
- Disaster context analysis and severity assessment.

### Web Dashboard
- Emergency alert monitoring.
- Geographical visualization of SOS events.
- Packet logs and packet history.
- Administrative analytics.
- Android mesh monitoring.

## 4. System Architecture

ResQNet follows a decentralized communication architecture with a centralized cloud backend.

### SOS Communication Workflow

1. **SOS Generation:** A victim activates the emergency SOS manually or through voice-triggered detection.
2. **Location Acquisition:** The Android application retrieves the victim's available GPS coordinates and location accuracy.
3. **Packet Creation:** An emergency packet is generated with relevant metadata.
4. **Offline Storage:** If internet connectivity is unavailable, the packet is stored in the DTN queue.
5. **Peer Discovery:** Nearby Android devices discover one another using Wi-Fi Direct.
6. **Packet Forwarding:** The emergency packet is transferred through connected mesh peers.
7. **Gateway Detection:** An internet-connected device acts as the gateway to the cloud.
8. **Cloud Synchronization:** The gateway uploads the emergency packet to the FastAPI backend.
9. **Dashboard Visualization:** The backend makes the emergency information available to the Next.js dashboard.

### Architecture Diagram

```text
          VICTIM ANDROID DEVICE
          (Offline SOS Generation)
                    |
                    v
          GPS + SOS PACKET CREATION
                    |
                    v
            DTN LOCAL QUEUE
                    |
                    v
          Wi-Fi Direct P2P Network
                    |
              Mesh Relays
                    |
                    v
          INTERNET-CONNECTED NODE
               (Gateway)
                    |
                    v
             FASTAPI BACKEND
                    |
          +---------+----------+
          |                    |
          v                    v
     SOS / ALERTS        PACKET STORAGE
          |                    |
          +---------+----------+
                    |
                    v
             NEXT.JS DASHBOARD
                    |
                    v
          EMERGENCY MONITORING
```

## 5. Technology Stack

| Component | Technology |
|---|---|
| Android Application | Kotlin |
| Android Architecture | MVVM |
| Device Communication | Wi-Fi Direct |
| Networking Model | MANET |
| Offline Communication | DTN Store-and-Forward |
| Local Storage | Room Database |
| Backend | Python, FastAPI |
| API Communication | REST API, Retrofit |
| Dashboard | Next.js |
| Location Services | Android Location Services |
| Voice Recognition | Android SpeechRecognizer |
| Version Control | Git and GitHub |

## 6. SOS Packet Structure

ResQNet uses structured emergency packets to transfer victim information across the mesh network.

Important packet attributes include:

| Field | Description |
|---|---|
| message_id | Unique emergency message identifier |
| timestamp | Time of SOS generation |
| victim_lat | Victim's geographical latitude |
| victim_lon | Victim's geographical longitude |
| hopCount | Number of forwarding hops |
| TTL | Time-to-Live value for packet forwarding |
| priority | Emergency packet priority |
| voiceDetected | Indicates voice-triggered SOS activation |
| silentMode | Indicates silent emergency mode |
| accuracyMeters | GPS location accuracy |
| routePath | Recorded packet forwarding path |
| payloadHash | Packet integrity verification hash |
| disasterRiskScore | Disaster severity/risk assessment score |

The packet metadata supports emergency identification, forwarding, location analysis, and backend processing.

## 7. Backend API

The FastAPI backend provides endpoints for emergency communication, packet synchronization, and monitoring.

| Endpoint | Purpose |
|---|---|
| `/sos` | SOS submission |
| `/syncPackets` | Synchronization of queued emergency packets |
| `/uploadAnalytics` | Upload Android analytics |
| `/alerts` | Retrieve emergency alerts |
| `/getAcknowledgement` | Retrieve SOS acknowledgement |
| `/disaster/context` | Retrieve disaster context information |

Additional monitoring endpoints are used by the dashboard.

Refer to the backend's FastAPI Swagger documentation for the current request and response schemas.

## 8. Physical Testing and Validation

ResQNet is being evaluated using actual Android devices to validate its offline communication capabilities.

### Physical Test: Offline-to-Online SOS Transmission

| Device | Role |
|---|---|
| vivo 1906 | Offline victim device |
| OPPO CPH2219 | Internet-connected gateway device |

**Test workflow:**

1. The vivo 1906 generates an SOS without internet connectivity.
2. The SOS packet is stored locally.
3. The packet is transferred through Wi-Fi Direct communication.
4. The OPPO CPH2219 receives the emergency packet.
5. The gateway synchronizes the packet with the FastAPI backend.

**Latest observed result:** Successful offline-to-online SOS transmission, with the packet reaching the FastAPI backend after approximately one minute.

Further testing is required to evaluate delivery latency, multi-hop forwarding, packet loss, network reliability, and performance under different connectivity conditions.

## 9. Installation and Configuration

The following instructions provide a general setup outline. Update repository-specific paths and configuration values according to the current source code.

### Prerequisites

- Android Studio
- Android device(s) supporting Wi-Fi Direct
- Python 3
- Node.js and npm
- Git
- Internet-connected computer for backend and dashboard hosting

### Clone the Repository

```bash
git clone <YOUR_GITHUB_REPOSITORY_URL>
cd <YOUR_PROJECT_DIRECTORY>
```

### Backend Setup

Navigate to the backend directory:

```bash
cd <BACKEND_DIRECTORY>
```

Create and activate a Python virtual environment:

```bash
python -m venv venv
```

Windows:

```bash
venv\Scripts\activate
```

Install the project dependencies:

```bash
pip install -r requirements.txt
```

Start the FastAPI server using the project's configured entry point:

```bash
uvicorn <MODULE>:app --reload --host 0.0.0.0 --port 8000
```

Access the API documentation at:

```text
http://localhost:8000/docs
```

### Dashboard Setup

Navigate to the dashboard directory:

```bash
cd <DASHBOARD_DIRECTORY>
```

Install dependencies:

```bash
npm install
```

Start the development server:

```bash
npm run dev
```

Access the dashboard using the local URL displayed by Next.js, typically:

```text
http://localhost:3000
```

### Android Application Setup

1. Open the Android project in Android Studio.
2. Allow Gradle synchronization to complete.
3. Configure the FastAPI backend URL in the application's Settings screen.
4. Connect the Android devices and install the application.
5. Grant the required location, microphone, and nearby-device permissions.
6. Enable the required voice monitoring and emergency settings.
7. Test Wi-Fi Direct connectivity between the devices.

**Important: Backend URL Configuration**

The Android device must communicate with the backend using an address reachable over the actual network.

- `10.0.2.2` is generally used by the Android emulator to access the host computer.
- A physical Android device should use the computer's reachable LAN IP address and backend port.
- The backend must listen on an appropriate network interface, and firewall rules must permit the connection.

For example:

```text
http://<YOUR_COMPUTER_LAN_IP>:8000/
```

Configure the dashboard's backend URL consistently with the backend deployment.

## 10. Limitations

- SOS delivery depends on the availability of nearby participating devices.
- Multi-hop forwarding performance requires further physical validation.
- Delivery latency can increase depending on network topology and gateway availability.
- GPS accuracy may vary depending on environmental conditions.
- Voice-triggered detection may be affected by background noise and speech recognition accuracy.
- Large-scale deployment and disaster-environment testing remain future validation requirements.

## 11. Future Enhancements

- Improve multi-hop routing and forwarding efficiency.
- Implement advanced duplicate packet detection and delivery acknowledgement mechanisms.
- Improve emergency prioritization through machine learning.
- Introduce optimized gateway selection.
- Improve mesh topology visualization.
- Conduct large-scale physical testing under different network conditions.
- Enhance packet delivery reliability and reduce synchronization latency.
- Extend disaster context analysis using additional real-world data sources.

## 12. Team Contributions

ResQNet is developed as a collaborative final-year engineering project.

| Member | Responsibility |
|---|---|
| Team Lead | Android application and mesh communication |
| Member 2 | Backend development and AI integration |
| Member 3 | Web dashboard development |

## 14. Contributing

Contributions, improvements, and suggestions are welcome.

1. Fork the repository.
2. Create a feature branch.
3. Implement and test your changes.
4. Commit your changes with meaningful messages.
5. Submit a pull request.

## 15. License

License information will be added when the project maintainers select and include an appropriate open-source license.

---
