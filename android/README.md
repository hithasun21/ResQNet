# ResQNet Android

**Crowdsourced Disaster Preparedness and Real-Time SOS Mesh Network using MANET and Delay Tolerant Networking**

Production-oriented Android module for the ResQNet research system. Compatible with FastAPI/Flask backend, React + Leaflet dashboard, and future DistilBERT AI services.

## Architecture

- **Pattern:** MVVM + Repository
- **Database:** Room (SQLite)
- **Mesh:** WiFi Direct + TCP sockets (port 8988)
- **DTN:** Store-and-forward queue with WorkManager retry
- **Cloud:** Retrofit → FastAPI (`/sendSOS`, `/syncPackets`, `/getAcknowledgement`, `/uploadAnalytics`)

```
app/src/main/java/com/resqnet/
├── api/              # Retrofit + DTOs
├── data/             # Location, AI hooks, disaster context
├── database/         # Room entities + DAOs
├── mesh/             # WiFi Direct, sockets, DTN, forwarding
├── networking/       # Connectivity + gateway detection
├── repository/       # SOS, Mesh, Analytics
├── services/         # Foreground mesh + voice monitoring
├── workers/          # WorkManager DTN/location
├── sensors/          # Accelerometer emergency detection
├── ui/               # Activities, fragments, adapters
├── viewmodel/        # MVVM ViewModels
└── utils/            # Permissions, hashing, device ID
```

## Requirements

- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android SDK 34
- Physical devices recommended for WiFi Direct mesh testing (emulator has limited P2P)

## Setup

### 1. Open project

```text
File → Open → ResQNet-Android/
```

### 2. Configure backend URL

Edit `app/build.gradle.kts`:

```kotlin
buildConfigField("String", "API_BASE_URL", "\"http://YOUR_SERVER_IP:8000/\"")
```

- Emulator → host machine: `http://10.0.2.2:8000/`
- Physical device → LAN IP of FastAPI server

### 3. Google Maps (optional)

Replace in `AndroidManifest.xml`:

```xml
<meta-data android:name="com.google.android.geo.API_KEY" android:value="YOUR_KEY"/>
```

### 4. Firebase (optional)

1. Add `google-services.json` to `app/`
2. Uncomment `id("com.google.gms.google-services")` in `app/build.gradle.kts`

### 5. Sync and build

```bash
./gradlew assembleDebug
```

Or **Build → Make Project** in Android Studio.

## Execution

1. Install on **two or more** Android devices with WiFi and Location enabled.
2. Grant all runtime permissions on splash screen.
3. Tap **SOS** on Device A — packet is stored locally, enqueued in DTN, and broadcast on mesh port 8988.
4. Device B (mesh peer) receives, deduplicates, relays (TTL/hop logic), and syncs to cloud if it has internet.
5. Monitor **Mesh Network** tab for discovered peers.
6. View **Packet Logs** for delivery analytics.
7. **History** shows all SOS events with transmission status.

## FastAPI Backend Contract

| Endpoint | Method | Purpose |
|----------|--------|---------|
| `/sendSOS` | POST | Single SOS upload |
| `/syncPackets` | POST | Batch packet sync |
| `/getAcknowledgement` | GET | Rescue unit ACK |
| `/uploadAnalytics` | POST | Chart.js analytics feed |
| `/disaster/context` | POST | Risk + satellite metadata |

SOS payload fields match `SendSOSRequest` in `api/dto/ApiDtos.kt` for Leaflet map markers and victim clustering.

## Key Features Implemented

| Feature | Implementation |
|---------|----------------|
| SOS alert system | `SOSRepository`, `EmergencySOSFragment` |
| WiFi Direct MANET | `WifiDirectManager`, `MeshSocketManager` |
| Multi-hop forwarding | `MeshForwardingEngine` (TTL, hop, loop prevention) |
| DTN queue | `DtnQueueManager`, `PacketRetryWorker` |
| Duplicate suppression | `DuplicateSuppressionManager` + SHA-256 |
| Priority queues | `PendingQueueDao` ORDER BY priority DESC |
| Hybrid mesh/internet | `GatewayDetector`, `ConnectivityMonitor` |
| Voice SOS | `VoiceMonitoringService` + `AiVoiceAnalyzerStub` |
| Silent mode | `triggerSOS(silentMode = true)` |
| Disaster context | `DisasterContextService`, `SatelliteImageService` stubs |
| Analytics | `AnalyticsRepository`, `PacketLogEntity` |
| AI readiness | `AiIntegrationHooks.kt` |

## Testing Mesh Without Backend

1. Run two devices on same WiFi Direct group.
2. SOS packets persist in Room even if cloud is unreachable.
3. DTN worker retries every 15 minutes; mesh service retries every 30 seconds.

## Research Extensions

- Replace `AiRiskClassifierStub` with FastAPI DistilBERT endpoint
- Implement full BLE GATT mesh in `BleMeshManager`
- Add `google-services.json` for Firestore sync
- Tune `DEFAULT_TTL` and `MAX_HOP_COUNT` in `build.gradle.kts`

## License

Academic/research use — ResQNet disaster communication system.
