import SwiftUI

struct ContentView: View {
    @StateObject private var location = LocationManager()
    @State private var baseUrl = "http://localhost:3000"
    @State private var deviceId = ""
    @State private var deviceToken = ""
    @State private var status = "Idle"

    var body: some View {
        Form {
            Section("Backend") {
                TextField("Base URL", text: $baseUrl)
                TextField("Device ID", text: $deviceId)
                TextField("Device Token", text: $deviceToken)
            }
            Section("Tracking") {
                Button("Request Location Permission") { location.requestPermission() }
                Button("Send Heartbeat") { sendHeartbeat() }
                Text(status).font(.footnote)
            }
            Section("Limitations") {
                Text("Simple iOS apps cannot remotely lock/wipe like Find My. MDM is required for full device control.")
                    .font(.footnote)
            }
        }
    }

    private func sendHeartbeat() {
        guard let loc = location.lastLocation else { status = "No location yet"; return }
        let api = ApiClient(baseUrl: baseUrl, deviceId: deviceId, deviceToken: deviceToken)
        api.heartbeat(lat: loc.coordinate.latitude, lng: loc.coordinate.longitude) { result in
            DispatchQueue.main.async { status = result }
        }
    }
}
