import Foundation

struct ApiClient {
    let baseUrl: String
    let deviceId: String
    let deviceToken: String

    func heartbeat(lat: Double, lng: Double, completion: @escaping (String) -> Void) {
        guard let url = URL(string: baseUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/")) + "/api/devices/\(deviceId)/heartbeat") else {
            completion("Invalid URL"); return
        }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(deviceToken, forHTTPHeaderField: "x-device-token")
        req.httpBody = try? JSONSerialization.data(withJSONObject: ["lat": lat, "lng": lng])
        URLSession.shared.dataTask(with: req) { _, resp, err in
            if let err = err { completion("Error: \(err.localizedDescription)"); return }
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            completion(code == 200 ? "Heartbeat sent" : "HTTP \(code)")
        }.resume()
    }
}
