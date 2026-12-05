# Developing Plain

## Requirements

- Android 8.0+
- JDK 21 (JDK 17 is not supported; `pdfiumandroid` requires JDK 21)
- Gradle 8.7
- Android SDK Platform 36
- Python 3.12

## Setup

### 1. Install JDK 21

Install JDK 21 and make sure `JAVA_HOME` points to its installation directory and that its `bin` directory is on your `PATH`.

Verify the installation:

```bash
java -version
```

### 2. Install Gradle 8.7

Install Gradle 8.7 and add its `bin` directory to your `PATH`.

This repository does not include a Gradle wrapper, so use the installed Gradle command.

Verify the installation:

```bash
gradle --version
```

### 3. Install the Android SDK

Install the Android SDK command-line tools or use Android Studio's SDK Manager.

Install **Android SDK Platform 36**.

Make sure sdk.dir points to the Android SDK root directory, not the platforms subdirectory.

Create a `local.properties` file in the repository root and set `sdk.dir` to your Android SDK root directory:

```properties
sdk.dir=/path/to/your/Android/Sdk
```

On Windows, use forward slashes in the path, for example:

```properties
sdk.dir=C:/Users/YourName/AppData/Local/Android/Sdk
```

`local.properties` is machine-specific and should not be committed.

### 4. Install Python 3.12

Install Python 3.12 and make sure it is available on your `PATH`.

Verify the installation:

```bash
python --version
```

Chaquopy will try to find Python 3.12 automatically. If it cannot locate the correct installation, set `CHAQUOPY_PYTHON` to the full path of your Python 3.12 executable.

On Windows PowerShell:

```powershell
$env:CHAQUOPY_PYTHON = "C:\Path\To\Python312\python.exe"
& $env:CHAQUOPY_PYTHON --version
```

On macOS/Linux:

```bash
export CHAQUOPY_PYTHON=/path/to/python3.12
"$CHAQUOPY_PYTHON" --version
```

The environment variable only needs to be set when Chaquopy cannot locate Python 3.12 automatically.

## Building

From the repository root, run:

```bash
gradle assembleDebug
```

The build automatically fetches the Stockfish binary if it is not already present.

The debug APK is produced at:

```text
app/build/outputs/apk/debug/app-debug.apk
```
