#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

#[tauri::command]
async fn snapshot(token: String) -> Result<String, String> {
    if token.len() != 43 || !token.bytes().all(|c| c.is_ascii_alphanumeric() || matches!(c, b'_' | b'-')) {
        return Err("Invalid session token".into());
    }
    tauri::async_runtime::spawn_blocking(move || {
        let agent: ureq::Agent = ureq::Agent::config_builder()
            .proxy(None)
            .max_redirects(0)
            .timeout_global(Some(std::time::Duration::from_secs(6)))
            .build().into();
        let mut response = agent.get("http://127.0.0.1:8765/v1/export.json")
            .header("Authorization", format!("Bearer {token}"))
            .call().map_err(|_| "Check the USB bridge and token".to_string())?;
        if response.status() != 200 { return Err("Unexpected response".into()); }
        response.body_mut().read_to_string().map_err(|_| "Could not read samples".into())
    }).await.map_err(|_| "Request interrupted".to_string())?
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![snapshot])
        .run(tauri::generate_context!())
        .expect("SignalPilot startup failed");
}
