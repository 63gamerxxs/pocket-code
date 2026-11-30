// The Rust side is a thin shell. On Android the Node servers (Pocket Code and FreeLLMAPI)
// are started by MainActivity (android/NodeBridge.kt) before the webview opens.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("error while running Pocket Code");
}
