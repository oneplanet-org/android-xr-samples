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

アプリを XREAL AURA にインストールした後、ダウンロードフォルダにある `gemma3-1b-it-int4.litertlm` を以下のコマンドで端末へ転送してください。

#### Windows（PowerShell）

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push "$env:USERPROFILE\Downloads\gemma3-1b-it-int4.litertlm" /sdcard/Android/data/com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3/files/model.litertlm

