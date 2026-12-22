# OnePlanetAndroidXRSample261224LocalLLMLiteRTLMGemma3

## 日本語

XREAL AURA（Android XR）アプリ開発で、完全オフラインのローカル LLM（LiteRT-LM × Gemma 3）を動かすサンプルプロジェクトです。

### 技術記事

- [XREAL AURA（Android XR）アプリ開発で完全オフラインのローカルLLM（LiteRT-LM × Gemma 3）を動かす方法](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-24-2)（2026年12月24日公開）

### デモ動画

[![XREAL AURA Local LLM LiteRT-LM Gemma 3 Demo](https://img.youtube.com/vi/HJ4dW-sStzQ/0.jpg)](https://www.youtube.com/watch?v=HJ4dW-sStzQ)

YouTube で再生する: https://www.youtube.com/watch?v=HJ4dW-sStzQ

### モデルファイルの配置

本サンプルでは以下のモデルを使用します（リポジトリには同梱しません）。

- リポジトリ: [litert-community/Gemma3-1B-IT](https://huggingface.co/litert-community/Gemma3-1B-IT/tree/main)
- ファイル: `gemma3-1b-it-int4.litertlm`

アプリを XREAL AURA にインストールした後、保存したモデルのパスを以下の `<path/to/gemma3-1b-it-int4.litertlm>` に置き換えて端末へ転送してください。

#### Windows（PowerShell）

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma3-1b-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3/files/model.litertlm

#### macOS（ターミナル）

    "$HOME/Library/Android/sdk/platform-tools/adb" push "<path/to/gemma3-1b-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3/files/model.litertlm

---

## English

Sample project demonstrating how to run a fully offline local LLM (LiteRT-LM × Gemma 3) in an Android XR app for XREAL AURA.

### Technical Article

- [How to Run a Fully Offline Local LLM (LiteRT-LM × Gemma 3) in an Android XR App for XREAL AURA](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-24-2) (Published December 24, 2026)

### Demo Video

[![XREAL AURA Local LLM LiteRT-LM Gemma 3 Demo](https://img.youtube.com/vi/HJ4dW-sStzQ/0.jpg)](https://www.youtube.com/watch?v=HJ4dW-sStzQ)

Watch on YouTube: https://www.youtube.com/watch?v=HJ4dW-sStzQ

### Model Setup

This sample uses the following model (not bundled in the repository):

- Repository: [litert-community/Gemma3-1B-IT](https://huggingface.co/litert-community/Gemma3-1B-IT/tree/main)
- File: `gemma3-1b-it-int4.litertlm`

After installing the app on XREAL AURA, replace `<path/to/gemma3-1b-it-int4.litertlm>` with the path to your downloaded file and push it to the device:

#### Windows (PowerShell)

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma3-1b-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3/files/model.litertlm

#### macOS (Terminal)

    "$HOME/Library/Android/sdk/platform-tools/adb" push "<path/to/gemma3-1b-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3/files/model.litertlm