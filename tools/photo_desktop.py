"""Run a Windows camera test on a private, non-input desktop, including the loading window."""
import ctypes as c
from ctypes import wintypes as w
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import uuid

if sys.platform != "win32":
    raise SystemExit("The isolated desktop launcher requires Windows.")

user = c.WinDLL("user32", use_last_error=True)
kernel = c.WinDLL("kernel32", use_last_error=True)
user.GetThreadDesktop.restype = user.CreateDesktopW.restype = w.HANDLE
KEY = "OOB_QA_DESKTOP"
PREFIX = "PhotoQA_"


class Startup(c.Structure):
    _fields_ = [("cb", w.DWORD), ("reserved", w.LPWSTR), ("desktop", w.LPWSTR), ("title", w.LPWSTR),
                ("x", w.DWORD), ("y", w.DWORD), ("width", w.DWORD), ("height", w.DWORD),
                ("columns", w.DWORD), ("rows", w.DWORD), ("fill", w.DWORD), ("flags", w.DWORD),
                ("show", w.WORD), ("reserved_size", w.WORD), ("reserved2", w.LPBYTE),
                ("stdin", w.HANDLE), ("stdout", w.HANDLE), ("stderr", w.HANDLE)]


class Process(c.Structure):
    _fields_ = [("process", w.HANDLE), ("thread", w.HANDLE), ("pid", w.DWORD), ("tid", w.DWORD)]


def require(result):
    if not result:
        raise c.WinError(c.get_last_error())
    return result


def verify():
    name = os.environ.get(KEY, "")
    current = w.HANDLE(require(user.GetThreadDesktop(kernel.GetCurrentThreadId())))
    actual = c.create_unicode_buffer(256)
    require(user.GetUserObjectInformationW(current, 2, actual, c.sizeof(actual), None))
    active = w.BOOL()
    require(user.GetUserObjectInformationW(current, 6, c.byref(active), c.sizeof(active), None))  # UOI_IO
    if active.value or not name.startswith(PREFIX) or actual.value != name:
        raise SystemExit("Photo QA refused the interactive desktop. Start with tools/photo_desktop.py.")
    print("PHOTO-DESKTOP verified", name, "input=off", flush=True)


def launch(args, log):
    name = PREFIX + uuid.uuid4().hex
    desk = w.HANDLE(require(user.CreateDesktopW(name, None, None, 0, 0x01FF, None)))
    try:
        # Setting lpDesktop explicitly also covers children without inherited handles.
        startup = Startup(cb=c.sizeof(Startup), desktop=name)
        info = Process()
        cmd = [sys.executable, str(Path(__file__).resolve()), "--worker", name, log, *args]
        line = c.create_unicode_buffer(subprocess.list2cmdline(cmd))
        require(kernel.CreateProcessW(sys.executable, line, None, None, False, subprocess.CREATE_NO_WINDOW,
                                      None, None, c.byref(startup), c.byref(info)))
        kernel.CloseHandle(w.HANDLE(info.thread))
        handle = w.HANDLE(info.process)
        try:
            if kernel.WaitForSingleObject(handle, -1) != 0:
                raise c.WinError(c.get_last_error())
            code = w.DWORD()
            require(kernel.GetExitCodeProcess(handle, c.byref(code)))
            return code.value
        finally:
            kernel.CloseHandle(handle)
    finally:
        user.CloseDesktop(desk)


def worker(name, log, *args):
    os.environ[KEY] = name
    os.environ["OOB_QA_BACKGROUND"] = "1"
    with open(log, "w", encoding="utf-8") as out:
        sys.stdout = sys.stderr = out
        verify()
        # Check inheritance before any JVM starts. Never reuse a daemon from the user's desktop.
        subprocess.run([sys.executable, __file__, "--probe"], check=True, stdout=out, stderr=out)
        if args == ("--check",):
            return 0
        if not Path("gradlew.bat").is_file() or "runClient" not in args:
            raise SystemExit("Run from the Forge or NeoForge project directory with runClient.")
        return subprocess.call([".\\gradlew.bat", "--no-daemon", *args], stdout=out, stderr=out)


if __name__ == "__main__":
    if sys.argv[1:2] == ["--probe"]:
        verify()
    elif sys.argv[1:2] == ["--worker"]:
        raise SystemExit(worker(*sys.argv[2:]))
    else:
        folder = Path("build/photoQA")
        folder.mkdir(exist_ok=True, parents=True)
        with tempfile.TemporaryDirectory(dir=folder) as temp:
            log = Path(temp).resolve() / "private.log"
            status = launch(sys.argv[1:], str(log))
            if log.exists():
                with log.open("rb") as src:
                    shutil.copyfileobj(src, sys.stdout.buffer)
            raise SystemExit(status)
