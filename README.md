# AntiGem Lite (Android)

Lightweight, future-proof Android AI Agent app with:
1. **Antigravity-Style AI Agent**: Think -> Act -> Observe tool-calling loop with Approval Guard, Emergency Stop, and local chat memory.
2. **Built-in AI Browser**: Live WebView with saved cookies (Manual Login / Human Takeover), Desktop Mode toggle, and `page-agent.js` DOM automation.
3. **Terminal + Termux Bridge**: Local shell with persistent working directory + optional Termux `RUN_COMMAND` bridge for full Python/FFmpeg/Node power.
4. **Workspace File Manager**: View/edit agent files and export directly to `Downloads/AntiGemLite/`.
5. **Dynamic API Config + GitHub Update Checker**: Switch between Gemini Native API and OpenAI-compatible APIs (OpenRouter, Groq, Ollama) without rebuilding the APK.

## Phone se APK Kaise Banayein (Zero PC, 100% Free)

1. GitHub par ek **New Repository** banao (e.g., `antigem-lite`).
2. Is ZIP ko extract karke saari files repo mein upload/push karo (make sure `.github/workflows/build-apk.yml` bhi upload ho).
3. GitHub repo ke **Actions** tab mein jao -> **Build AntiGem Lite APK** workflow automatically start ho jayega (~3-5 min).
4. Workflow green tick hote hi us par tap karo -> neeche **Artifacts** mein **`AntiGem-Lite-APK`** download karke install kar lo!
5. Future updates ke liye **Settings** tab mein apna `username/repo` daal kar **Check Updates** tap kar sakte ho.

## Termux Bridge Setup (Optional)
Full Python/Node/FFmpeg ke liye Termux (F-Droid ya GitHub version) install karke yeh run karo:
```bash
echo "allow-external-apps=true" >> ~/.termux/termux.properties
termux-reload-settings
```
Phir AntiGem Lite ke **Settings** mein **Termux Bridge** ON kar do.
