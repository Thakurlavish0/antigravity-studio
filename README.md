<div align="center">

  # Antigravity Studio

  ### *The Glass UI autonomous AI development workspace for Android.*

  **Code with LarpCode (OpenCode), Google Antigravity CLI, and DeepSeek Harness — edit projects, run real Linux commands, and preview live web servers directly on your phone.**

  <br />

  [![Latest release](https://img.shields.io/github/v/release/Thakurlavish0/antigravity-studio?label=Release&color=7C8CFF&style=flat-square&logo=github&logoColor=white)](https://github.com/Thakurlavish0/antigravity-studio/releases/latest)
  [![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#system-requirements)
  [![ARM64](https://img.shields.io/badge/CPU-ARM64-38BDF8?style=flat-square)](#system-requirements)
  [![MIT License](https://img.shields.io/badge/License-MIT-8B7CF6?style=flat-square&logo=opensourceinitiative&logoColor=white)](LICENSE)

  <br />

  [**Latest Release (v8)**](https://github.com/Thakurlavish0/antigravity-studio/releases/latest) &nbsp;•&nbsp;
  [**Quickstart Guide**](#quickstart) &nbsp;•&nbsp;
  [**Coding Agents**](#coding-agents) &nbsp;•&nbsp;
  [**Architecture**](#architecture) &nbsp;•&nbsp;
  [**Build from Source**](#developer-guides)

</div>

<br />

> [!IMPORTANT]
> **Environment Security Notice**  
> Antigravity Studio runs on **ARM64 Android devices** using a private userspace PRoot layer. While isolated from other apps via standard Android sandbox permissions, PRoot is not a virtualization boundary or hardened security jail. Only execute projects and dependencies you own or trust.

<br />

## Capabilities

Antigravity Studio pairs a **frosted Glass UI (Jetpack Compose)** with a self-contained **Ubuntu 20.04 LTS ARM64 subsystem**, giving you a full AI-powered software development studio in your pocket with no root access, no unlocked bootloader, and no external Termux setup required.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Multi-Agent Coding</h3>
      <p>Native integrations for <b>LarpCode</b> (OpenCode V2 fork), <b>Google Antigravity CLI (<code>agy</code>)</b>, and <b>DeepSeek Harness (<code>dsh</code>)</b> — each with isolated settings, model discovery, and resumable project sessions.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Frosted Glass UI</h3>
      <p>Multi-orb <code>GlassBackdrop</code> canvas with translucent <code>glassPanel</code> / <code>glassBar</code> surfaces across Projects, Workspace, Chat composer, AI Agent controls, and Settings (dark &amp; light palettes).</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Isolated Linux Subsystem</h3>
      <p>A full Ubuntu 20.04 ARM64 userspace running inside PRoot with Node.js, npm, Git, OpenSSL, and GNU shell tooling out of the box.</p>
    </td>
    <td width="50%" valign="top">
      <h3>Instant Web Preview</h3>
      <p>Running a Vite, Next.js, or Express dev server? Preview and debug web apps live in a sandboxed mobile WebView with console telemetry.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Keystore-Grade Encryption</h3>
      <p>API keys are encrypted using hardware-backed Android Keystore AES-256-GCM. No telemetry, no remote relays, and cleartext HTTP is blocked for non-local custom endpoints.</p>
    </td>
    <td width="50%" valign="top">
      <h3>On-Device Android Builds</h3>
      <p>Build, install, and launch Android APKs directly on your phone without USB or wireless ADB pairing, plus optional Python, C/C++, and PHP toolchains.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Native File Workflow</h3>
      <p>Browse, edit, search, and attach files directly inside the app, and import/export projects via Android Storage Access Framework (SAF).</p>
    </td>
    <td width="50%" valign="top">
      <h3>Built-In Crash Diagnostics</h3>
      <p>Inspect and share the latest crash stack trace directly from <b>Settings → Last Crash Report</b> to troubleshoot issues quickly.</p>
    </td>
  </tr>
</table>

<br />

## Coding Agents

| Agent | Authentication | Model Discovery & Controls | Isolation |
| :--- | :--- | :--- | :--- |
| **LarpCode** *(OpenCode V2 fork)* | Anonymous free `opencode/*` pool + PTY-wrapped `auth login` for connected providers | Live `--standalone models` picker, ACP `session/set_config_option`, Free Fallback, Auto-Rotate, Force Tor, Egress Route (WARP/Tor), Auto JB, Usage/Reset/Doctor | Dedicated LarpCode config (`larpcode-settings.json` / `larpcode-abliterated.json`) |
| **Google Antigravity CLI (`agy`)** | Official Google OAuth flow in system browser | Version-pinned online download, model & reasoning effort selection | Dedicated `agy` bridge and persistent Linux home |
| **DeepSeek Harness (`dsh`)** | API-key providers (DeepSeek, OpenRouter, Kimi, OpenCode Go, Custom API) | On-demand runtime, per-project `x-opencode-session` routing | Dedicated DSH bridge and encrypted settings |

### LarpCode Native OpenCode Mode
- **Zero-Login Free Models**: Built-in `opencode/*` models work out of the box via `opencode.ai`'s free pool (with optional Pollinations fallback when **Free Fallback** is enabled).
- **Connect More Providers**: Tap **Connect / Manage Providers (`auth login`)** to run an interactive PTY-wrapped login inside the built-in Linux terminal and sync connected providers via `--standalone auth list --format json`.
- **PRoot-Safe Execution**: CLI commands (`models`, `auth`, `usage`, `reset`) run in `--standalone` mode with a 60s cold-start timeout to prevent background daemon hangs inside Android PRoot.

### Google Antigravity CLI
Select **Antigravity**, install the CLI, and tap **Sign in with Google**. Antigravity Studio launches the official `agy` login flow in your system browser and passes the returned one-time code back to the waiting CLI process — never embedding Google login in a WebView or reading OAuth tokens directly.

> [!WARNING]
> Antigravity tasks launch with `--dangerously-skip-permissions`, allowing the agent to run tools without per-step approval prompts. Use it only with projects and prompts you trust. Account quotas and service limits still apply.

<br />

## Quickstart

### 1. Install
Download the latest release from [GitHub Releases](https://github.com/Thakurlavish0/antigravity-studio/releases/latest) or build from source below.

```text
Package ID          : com.antigravity.studio
Target Architecture : ARM64 (arm64-v8a)
Minimum OS Level    : Android 9.0 (API 28)
```

### 2. Guided Bootstrap
Launch **Antigravity Studio** and follow the setup wizard:
1. **System Readiness** — Verifies ARM64 architecture, storage, and background service permissions.
2. **Toolchains** — Installs the core Ubuntu 20.04 ARM64 PRoot runtime and any optional language stacks (Python, Android/JVM, C/C++, PHP).
3. **AI Agent** — Choose **LarpCode**, **Antigravity**, or **DeepSeek** and pick your model.

### 3. Create & Build
1. Tap **New Project** or import an existing folder.
2. Open the **AI Workspace** and describe what you want to build.
3. Watch the agent inspect files, write code, run terminal commands, and launch live web previews or on-device APK builds.

<br />

## Analyze Artifacts with REA

Open a project and go to **Files → Analyze with REA** to run [REA](https://github.com/morluto/rea) inside the app's Linux runtime (supports APK/archive inventory, JavaScript/Electron, SQLite schemas, .NET/PE, Go/Rust metadata, and HAR/SAZ/qlog recordings).

For analyses requiring desktop providers (such as JADX or macOS Mach-O tools), connect over USB and start the companion server:

```sh
adb reverse tcp:8765 tcp:8765
python3 scripts/rea-companion.py
```

Enter `http://127.0.0.1:8765` and the printed pairing token inside the app.

<br />

## Architecture

Antigravity Studio bridges native Android Jetpack Compose to an isolated PRoot Linux execution layer via a C++ JNI bridge:

```mermaid
flowchart TB
    subgraph Host[" Android Native Host (Kotlin + Jetpack Compose Glass UI) "]
        UI["Glass UI Layer<br/>Projects • Chat • Terminal • Web Preview • Settings"]
        Service["Foreground Runtime Service<br/>Process Lifecycle & WakeLocks"]
        Keystore["Android Keystore<br/>AES-256-GCM Credentials"]
        Bridge["C++ JNI Process Bridge<br/>Native Launcher & Pipe/PTY Multiplexer"]
    end

    subgraph Subsystem[" Private Linux Subsystem (PRoot ARM64) "]
        Ubuntu["Ubuntu 20.04 LTS Subsystem<br/>Rootless Userspace Environment"]
        Agent["Agent Registry<br/>LarpCode • Antigravity • DeepSeek"]
        Tools["Development Toolchains<br/>Node.js • Git • Python • C++ • Android"]
        Workspace["Local Project Workspace<br/>Files • Git History • Checkpoints"]
    end

    subgraph Cloud[" Model Providers "]
        OpenCode["OpenCode / LarpCode Providers"]
        Antigravity["Google Antigravity Service"]
        APIs["DeepSeek / OpenRouter / Kimi / Custom APIs"]
    end

    UI <--> Service
    Service <--> Bridge
    Bridge <--> Subsystem
    Keystore -.-> UI
    Agent <--> OpenCode
    Agent <--> Antigravity
    Agent <--> APIs
    Agent --> Tools
    Tools <--> Workspace
    UI -.-> Workspace

    classDef hostStyle fill:#0f172a,stroke:#38bdf8,stroke-width:1.5px,color:#f8fafc;
    classDef subStyle fill:#1e1b4b,stroke:#818cf8,stroke-width:1.5px,color:#f8fafc;
    classDef cloudStyle fill:#18181b,stroke:#7c8cff,stroke-width:1.5px,color:#f8fafc;

    class UI,Service,Keystore,Bridge hostStyle;
    class Ubuntu,Agent,Tools,Workspace subStyle;
    class OpenCode,Antigravity,APIs cloudStyle;
```

<br />

## System Requirements

| Metric | Minimum Specification | Recommended Specification |
| :--- | :--- | :--- |
| **Operating System** | Android 9.0 (API 28) | Android 13.0+ (API 33+) |
| **CPU Architecture** | 64-bit ARM (`arm64-v8a`) | 8-Core ARM64 (Snapdragon 8 Gen 1+ / Dimensity) |
| **RAM** | 4 GB | 8 GB or more |
| **Free Storage** | 2.5 GB (Base Runtime) | 8.0 GB+ (Multi-language toolchains & build caches) |
| **Network** | Stable connection for setup & API | High-speed Wi-Fi during initial rootfs provisioning |

<br />

## Developer Guides

<details>
<summary><b>Building from source (Android Studio / Gradle &amp; NDK)</b></summary>

<br />

### Prerequisites
- **Java Development Kit**: JDK 17 (Eclipse Temurin or OpenJDK)
- **Android SDK**: API Level 36 (`compileSdk 36`)
- **Android NDK**: `28.2.13676358`
- **CMake**: `3.22.1`

### Clone & Build Debug APK
```bash
# Clone with submodules (proot & libandroid-shmem)
git clone --recurse-submodules https://github.com/Thakurlavish0/antigravity-studio.git
cd antigravity-studio

# Run unit tests and build the ARM64 online debug APK
./gradlew testOnlineDebugUnitTest assembleOnlineDebug

# Install on a connected device
adb install -r app/build/outputs/apk/online/debug/app-online-debug.apk
```

</details>

<details>
<summary><b>Repository directory structure</b></summary>

<br />

```text
antigravity-studio/
├── app/src/main/
│   ├── java/com/antigravity/studio/
│   │   ├── data/       # Preferences, Keystore AES encryption, persistence
│   │   ├── model/      # Projects, Chats, Files, ACP & Agent models
│   │   ├── runtime/    # PRoot installer, LarpCode/Antigravity/DSH bridges, services
│   │   └── ui/         # Jetpack Compose Glass UI screens, Theme.kt, GlassUi.kt
│   ├── cpp/            # Native C++ launcher and process bridge
│   ├── assets/         # Rootfs checksums, licenses, base configuration
│   └── res/            # Adaptive orbital "A" prism icon, drawables, strings
├── third_party/        # Submodules: proot & libandroid-shmem
├── scripts/            # REA companion & helper scripts
└── docs/               # Provider & architecture documentation
```

</details>

<details>
<summary><b>Security model &amp; current limitations</b></summary>

<br />

- **Zero Cloud Intermediaries**: Connects directly to your chosen provider endpoint with no telemetry or proxy relays.
- **Hardened Networking & Storage**: HTTPS + GitHub release host allowlisting and `..` path-traversal rejection for manifest downloads, cleartext `http://` blocked for non-local custom providers, `0600` ACP cache logs, and API-key redaction in error output.
- **ARM64 Only**: Exclusively supports 64-bit ARM (`arm64-v8a`) hardware.
- **PRoot Boundaries**: Kernel-level virtualization (Docker, KVM, `systemd`, nested emulators) is not supported under PRoot.
- **Battery Optimization**: Exempt Antigravity Studio from aggressive OS battery optimization for long builds or agent runs.

</details>

<br />

## Author & Credits

- **Author**: **Lavish Thakur** ([@Thakurlavish0](https://github.com/Thakurlavish0))
- **Upstream Base**: Forked and heavily re-engineered from [Mobile-Harness](https://github.com/techjarves/Mobile-Harness) (MIT License).
- **Third-Party Licenses**: Compiled in [`app/src/main/assets/licenses`](app/src/main/assets/licenses).

<br />

## License

This project is licensed under the [MIT License](LICENSE). Third-party runtime binaries and packages remain governed by their respective upstream licenses.
