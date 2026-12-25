# OnePlanetAndroidXRSample261225OfflineAITranslation

## 日本語

XREAL AURA（Android XR）アプリ開発 英語の案内表示や説明書を完全オフラインAIで翻訳する方法（ML Kit × ローカルLLM Gemma 4 E2B）のサンプルプロジェクトです。

### 技術記事

- [XREAL AURA（Android XR）アプリ開発 英語の案内表示や説明書を完全オフラインAIで翻訳する方法（ML Kit × ローカルLLM Gemma 4 E2B）](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-25-3)（2026年12月25日公開）

### デモ動画

[![XREAL AURA Offline AI Translation Demo](https://img.youtube.com/vi/S7yfyGkn3zM/0.jpg)](https://www.youtube.com/watch?v=S7yfyGkn3zM)

YouTube で再生する: https://www.youtube.com/watch?v=S7yfyGkn3zM

### モデルファイルの配置

本サンプルではローカルLLMとして以下のモデルを使用します（リポジトリには同梱しません）。

- リポジトリ: [google/gemma-3n-E2B-it-litert-lm](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm)
- ファイル: `gemma-3n-E2B-it-int4.litertlm`

アプリを XREAL AURA にインストールした後、以下のコマンドでモデルを端末へ転送してください（`<path/to/gemma-3n-E2B-it-int4.litertlm>` は実際のファイルパスに置き換えてください）。

#### Windows（PowerShell）

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225offlineaitranslation/files/gemma-3n-E2B-it-int4.litertlm

#### macOS（ターミナル）

    "$HOME/Library/Android/sdk/platform-tools\adb" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225offlineaitranslation/files/gemma-3n-E2B-it-int4.litertlm

---

## English

Sample project for translating English signs and manuals with a fully offline AI in an Android XR app for XREAL AURA (ML Kit × Local LLM Gemma 4 E2B).

### Technical Article

- [How to Translate English Signs and Manuals with a Fully Offline AI in an Android XR App for XREAL AURA (ML Kit × Local LLM Gemma 4 E2B)](https://1planet.co.jp/tech-blog/xreal-aura-android-xr-oneplanet-2612-25-3) (Published December 25, 2026)

### Demo Video

[![XREAL AURA Offline AI Translation Demo](https://img.youtube.com/vi/S7yfyGkn3zM/0.jpg)](https://www.youtube.com/watch?v=S7yfyGkn3zM)

Watch on YouTube: https://www.youtube.com/watch?v=S7yfyGkn3zM

### Model Setup

This sample uses the following local LLM model (not bundled in the repository):

- Repository: [google/gemma-3n-E2B-it-litert-lm](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm)
- File: `gemma-3n-E2B-it-int4.litertlm`

After installing the app on XREAL AURA, push the model to the device using the command for your OS (replace `<path/to/gemma-3n-E2B-it-int4.litertlm>` with the path to your file):

#### Windows (PowerShell)

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225offlineaitranslation/files/gemma-3n-E2B-it-int4.litertlm

#### macOS (Terminal)

    "$HOME/Library/Android/sdk/platform-tools/adb" push "<path/to/gemma-3n-E2B-it-int4.litertlm>" /sdcard/Android/data/com.example.oneplanetandroidxrsample261225offlineaitranslation/files/gemma-3n-E2B-it-int4.litertlm