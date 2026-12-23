# OnePlanetAndroidXRSample261225LocalImageLLM

## 日本語

XREAL AURA（Android XR）アプリ開発で、ARグラスで見ているものを完全オフラインAIが説明するアプリを作る方法（LiteRT-LM × Gemma 3n）のサンプルプロジェクトです。

### 技術記事

- [XREAL AURA（Android XR）アプリ開発でARグラスで見ているものを完全オフラインAIが説明するアプリを作る方法（LiteRT-LM × Gemma 3n）](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-25-2)（2026年12月25日公開）

### デモ動画

[![XREAL AURA Local Image LLM LiteRT-LM Gemma 3n Demo](https://img.youtube.com/vi/aHn-eEB0VQY/0.jpg)](https://www.youtube.com/watch?v=aHn-eEB0VQY)

YouTube で再生する: https://www.youtube.com/watch?v=aHn-eEB0VQY

### モデルファイルの配置

本サンプルではローカルLLMとして以下のモデルを使用します（リポジトリには同梱しません）。

- リポジトリ: [google/gemma-3n-E2B-it-litert-lm](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm)
- ファイル: `gemma-3n-E2B-it-int4.litertlm`

アプリを XREAL AURA にインストールした後、以下のコマンドでモデルを端末へ転送してください（`<path/to/gemma-3n-E2B-it-int4.litertlm>` は実際のファイルパスに置き換えてください）。

#### Windows（PowerShell）

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225localimagellm/files/gemma-3n-E2B-it-int4.litertlm

#### macOS（ターミナル）

    "$HOME/Library/Android/sdk/platform-tools/adb" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225localimagellm/files/gemma-3n-E2B-it-int4.litertlm

---

## English

Sample project for building an app on XREAL AURA (Android XR) where a fully offline AI explains what you are seeing through the AR glasses (LiteRT-LM × Gemma 3n).

### Technical Article

- [How to Build an App on XREAL AURA (Android XR) Where a Fully Offline AI Explains What You See Through AR Glasses (LiteRT-LM × Gemma 3n)](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-25-2) (Published December 25, 2026)

### Demo Video

[![XREAL AURA Local Image LLM LiteRT-LM Gemma 3n Demo](https://img.youtube.com/vi/aHn-eEB0VQY/0.jpg)](https://www.youtube.com/watch?v=aHn-eEB0VQY)

Watch on YouTube: https://www.youtube.com/watch?v=aHn-eEB0VQY

### Model Setup

This sample uses the following local LLM model (not bundled in the repository):

- Repository: [google/gemma-3n-E2B-it-litert-lm](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm)
- File: `gemma-3n-E2B-it-int4.litertlm`

After installing the app on XREAL AURA, push the model to the device using the command for your OS (replace `<path/to/gemma-3n-E2B-it-int4.litertlm>` with the path to your file):

#### Windows (PowerShell)

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225localimagellm/files/gemma-3n-E2B-it-int4.litertlm

#### macOS (Terminal)

    "$HOME/Library/Android/sdk/platform-tools/adb" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225localimagellm/files/gemma-3n-E2B-it-int4.litertlm