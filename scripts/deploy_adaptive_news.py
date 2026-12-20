"""Build and run the local Adaptive News demo on Windows."""

import argparse
import ctypes
import json
import os
import socket
import subprocess
import sys
import time
from importlib import metadata
from pathlib import Path
from urllib.request import ProxyHandler, build_opener

ROOT = Path(__file__).resolve().parents[1]
LAB = ROOT / ".lab"
LAB_AVD = LAB / "avd/AdaptiveNewsLab.ini"
ANDROID = ROOT / "android"
APK = ANDROID / "app/build/outputs/apk/debug/app-debug.apk"
API = "http://127.0.0.1:8000"
PACKAGE = "com.adaptivenews.app"
HTTP = build_opener(ProxyHandler({}))


def configure_android():
    for java in (LAB / "jdk").glob("jdk-17*/bin/java.exe"):
        os.environ["JAVA_HOME"] = str(java.parents[1])
        break
    if (LAB / "gradle").is_dir():
        os.environ["GRADLE_USER_HOME"] = str(LAB / "gradle")
    if LAB_AVD.is_file():
        os.environ["ANDROID_AVD_HOME"] = str(LAB_AVD.parent)
    for sdk in (LAB / "android-sdk", os.getenv("ANDROID_HOME"), os.getenv("ANDROID_SDK_ROOT"),
                Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk"):
        if sdk and (Path(sdk) / "platform-tools/adb.exe").is_file():
            os.environ["ANDROID_HOME"] = os.environ["ANDROID_SDK_ROOT"] = str(sdk)
            os.environ["PATH"] = os.pathsep.join(
                [str(Path(sdk) / "platform-tools"), str(Path(sdk) / "emulator"), os.environ["PATH"]]
            )
            break


def prepare_backend():
    requirements = ROOT / "backend/requirements.txt"
    for line in requirements.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        name, version = line.split("==")
        try:
            if metadata.version(name) == version:
                continue
        except metadata.PackageNotFoundError:
            pass
        subprocess.run([sys.executable, "-m", "pip", "install", "-r", requirements], check=True)
        break

    data = Path(os.getenv("ADAPTIVE_NEWS_DATA_DIR") or ROOT / "backend/generated")
    if not data.exists():
        print("Đang tạo dữ liệu tin tức và ảnh WebP lần đầu...")
        subprocess.run([sys.executable, "-m", "backend.generate", "--output", data], check=True)
    for filename in ("manifest.json", "articles.sqlite3", "images/360/1.webp"):
        if not (data / filename).is_file():
            raise RuntimeError(f"Thiếu {data / filename}. Kiểm tra bộ dữ liệu trong {data}.")
    return json.loads((data / "manifest.json").read_text(encoding="utf-8"))


def request_json(path):
    with HTTP.open(API + path, timeout=2) as response:
        return json.load(response)


def start_backend(manifest):
    with socket.socket() as connection:
        connection.settimeout(1)
        busy = connection.connect_ex(("127.0.0.1", 8000)) == 0
    server = None
    if not busy:
        server = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", "backend.main:app", "--host", "127.0.0.1",
             "--port", "8000", "--reload", "--reload-dir", "backend", "--reload-delay", "2"],
            creationflags=subprocess.CREATE_NEW_CONSOLE,
        )
    deadline = time.monotonic() + (5 if busy else 35)
    while True:
        if server and server.poll() is not None:
            raise RuntimeError("Uvicorn đã dừng. Kiểm tra cửa sổ backend.")
        try:
            if (request_json("/health").get("status") == "ok"
                    and request_json("/v1/meta/dataset").get("dataset_sha256") == manifest["dataset_sha256"]
                    and request_json("/v1/articles?limit=1").get("items")):
                print(f"Backend sẵn sàng tại {API} ({manifest['record_count']} bài).")
                return
        except (OSError, ValueError, AttributeError):
            pass
        if time.monotonic() >= deadline:
            if busy:
                raise RuntimeError("Cổng 8000 đang bận hoặc API dùng bộ dữ liệu khác. Hãy kiểm tra dịch vụ đang chạy.")
            raise RuntimeError("Backend chưa sẵn sàng. Kiểm tra cửa sổ Uvicorn.")
        time.sleep(0.5)


def adb(*args, timeout=10):
    return subprocess.check_output(["adb", *args], timeout=timeout, text=True,
                                   encoding="utf-8", errors="replace").strip()


def find_device():
    online = [line.split()[0] for line in adb("devices").splitlines() if line.endswith("\tdevice")]
    for serial in online:
        if not serial.startswith("emulator-"):
            continue
        if not LAB_AVD.is_file() or adb("-s", serial, "shell", "getprop", "ro.boot.qemu.avd_name") == LAB_AVD.stem:
            return serial
    if not LAB_AVD.is_file() and len(online) == 1:
        return online[0]
    return None


def start_device():
    adb("start-server", timeout=30)
    serial = find_device()
    if serial:
        print(f"Dùng lại {serial}.")
        return serial, None
    avds = subprocess.check_output(["emulator", "-list-avds"], text=True, timeout=15).split()
    if not avds:
        raise RuntimeError("Không tìm thấy máy ảo Android hoặc thiết bị đã bật USB debugging.")
    avd = LAB_AVD.stem if LAB_AVD.is_file() else avds[0]
    print(f"Đang mở máy ảo {avd}...")
    LAB.mkdir(exist_ok=True)
    with (LAB / "deploy-emulator.log").open("w") as log:
        emulator = subprocess.Popen(
            ["emulator", "-avd", avd, "-no-snapshot", "-no-boot-anim"],
            stdout=log, stderr=subprocess.STDOUT, creationflags=subprocess.CREATE_NO_WINDOW,
        )
    return None, emulator


def wait_for_boot(serial, emulator):
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        if not serial:
            serial = find_device()
        if serial:
            try:
                if adb("-s", serial, "shell", "getprop", "sys.boot_completed") == "1":
                    return serial
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
                pass  # ADB can reconnect during boot.
        if emulator and emulator.poll() not in (None, 0):
            raise RuntimeError("Máy ảo đã dừng. Xem .lab/deploy-emulator.log.")
        time.sleep(2)
    raise RuntimeError("Android chưa khởi động xong sau 180 giây. Kiểm tra adb devices và .lab/deploy-emulator.log.")


def show_emulator(serial):
    name = adb("-s", serial, "shell", "getprop", "ro.boot.qemu.avd_name")
    port = serial.removeprefix("emulator-")
    user32 = ctypes.windll.user32
    user32.FindWindowW.restype = ctypes.c_void_p
    window = user32.FindWindowW(None, f"Android Emulator - {name}:{port}")
    if window:
        handle = ctypes.c_void_p(window)
        if user32.IsIconic(handle):
            user32.ShowWindow(handle, 9)  # SW_RESTORE
        user32.SetForegroundWindow(handle)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--skip-build", action="store_true", help="Reuse the last debug APK")
    args = parser.parse_args()
    os.chdir(ROOT)
    configure_android()
    print("[1/5] Kiểm tra thư viện Python và dữ liệu...")
    manifest = prepare_backend()
    print("[2/5] Khởi động FastAPI...")
    start_backend(manifest)
    print("[3/5] Kiểm tra thiết bị Android...")
    serial, emulator = start_device()
    if not args.skip_build:
        print("[4/5] Build APK debug...")
        build_env = os.environ.copy()
        # The original AdaptiveNewsLab install was signed with the user-profile
        # debug key, even on machines with a separate system ANDROID_USER_HOME.
        profile = Path.home() / ".android"
        if LAB_AVD.is_file() and (profile / "debug.keystore").is_file():
            build_env["ANDROID_USER_HOME"] = str(profile)
        subprocess.run(["cmd.exe", "/d", "/c", "gradlew.bat", ":app:assembleDebug",
                        "--max-workers=4", "--console=plain"], env=build_env, cwd=ANDROID, check=True)
    else:
        print("[4/5] Dùng APK có sẵn.")
    if not APK.is_file():
        raise RuntimeError(f"Không tìm thấy {APK}. Chạy lại không kèm --skip-build.")
    print("[5/5] Chờ Android sẵn sàng, cài đặt và mở app...")
    serial = wait_for_boot(serial, emulator)
    target = ("-s", serial)
    if not serial.startswith("emulator-"):
        adb(*target, "reverse", "tcp:8000", "tcp:8000")
    subprocess.run(["adb", *target, "install", "-r", APK], check=True, timeout=120)
    if serial.startswith("emulator-"):
        adb(*target, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
        adb(*target, "shell", "wm", "dismiss-keyguard")
    result = adb(*target, "shell", "am", "start", "-S", "-W", "-n",
                 f"{PACKAGE}/.ui.MainActivity", timeout=45)
    if "Status: ok" not in result:
        raise RuntimeError(f"Không mở được app trên {serial}.\n{result}")
    if serial.startswith("emulator-"):
        show_emulator(serial)
    print(f"Đã mở Adaptive News trên {serial}. Backend: {API}/health")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        sys.exit(f"Lỗi: {error}")
